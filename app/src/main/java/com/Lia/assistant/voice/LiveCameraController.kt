package com.Lia.assistant.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Privacy-first, non-interrupting Camera2 controller.
 * - Live AI frames (~1 fps normal, ~0.4 fps on weak network) stay strictly in memory.
 * - Zoom in/out, photo capture, and background video recording run without interrupting voice chat.
 * - Video recording captures video-only MP4 during live voice mode so mic audio is never stolen.
 * - Photos and videos save via MediaStore (zero broad storage permissions required).
 */
object LiveCameraController {
    private const val NORMAL_INTERVAL_MS = 1_000L
    private const val WEAK_NET_INTERVAL_MS = 2_500L
    private const val NORMAL_MAX_SIDE = 512
    private const val WEAK_NET_MAX_SIDE = 384
    private const val NORMAL_JPEG_QUALITY = 70
    private const val WEAK_NET_JPEG_QUALITY = 50
    private const val PHOTO_JPEG_QUALITY = 92
    private const val TARGET_WIDTH = 960
    private const val TARGET_HEIGHT = 720
    private const val ZOOM_STEP = 0.5f

    private val lock = Any()

    private val _isCameraOn = MutableStateFlow(false)
    val isCameraOn: StateFlow<Boolean> = _isCameraOn.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _userPausedCamera = MutableStateFlow(false)
    val userPausedCamera: StateFlow<Boolean> = _userPausedCamera.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1.0f)
    val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _isRecordingVideo = MutableStateFlow(false)
    val isRecordingVideo: StateFlow<Boolean> = _isRecordingVideo.asStateFlow()

    private var handlerThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var activeCallback: ((ByteArray) -> Unit)? = null
    private var appContext: Context? = null
    private var sensorOrientation = 0
    private var activeFront = true
    private var activeSize = Size(TARGET_WIDTH, TARGET_HEIGHT)
    private var activeArraySize: Rect? = null
    private var maxZoomRatio = 4.0f
    private var currentZoom = 1.0f

    private var mediaRecorder: MediaRecorder? = null
    private var videoPfd: ParcelFileDescriptor? = null
    private var videoMediaUri: Uri? = null
    private var videoFallbackFile: File? = null

    @Volatile
    private var pendingPhotoCallback: ((Boolean) -> Unit)? = null

    @Volatile
    private var pendingStartVideo = false

    @Volatile
    private var lastFrameSentMs = 0L

    @Volatile
    private var isStarting = false

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun resetUserPreference() {
        _userPausedCamera.value = false
        _isFrontCamera.value = true
        currentZoom = 1.0f
        _zoomRatio.value = 1.0f
    }

    fun startIfAllowed(context: Context, onFrame: (ByteArray) -> Unit): Boolean {
        val ctx = context.applicationContext
        if (_userPausedCamera.value || !hasPermission(ctx)) return false
        return startInternal(ctx, _isFrontCamera.value, onFrame)
    }

    fun resumeByUser(context: Context, onFrame: (ByteArray) -> Unit): Boolean {
        val ctx = context.applicationContext
        if (!hasPermission(ctx)) return false
        _userPausedCamera.value = false
        return startInternal(ctx, _isFrontCamera.value, onFrame)
    }

    fun pauseByUser() {
        _userPausedCamera.value = true
        stopInternal()
    }

    fun switchLens(context: Context, front: Boolean, onFrame: (ByteArray) -> Unit): Boolean {
        val ctx = context.applicationContext
        _isFrontCamera.value = front
        _userPausedCamera.value = false
        currentZoom = 1.0f
        _zoomRatio.value = 1.0f
        if (!hasPermission(ctx)) return false
        stopInternal()
        return startInternal(ctx, front, onFrame)
    }

    fun zoomIn(): Float = adjustZoom(+ZOOM_STEP)
    fun zoomOut(): Float = adjustZoom(-ZOOM_STEP)

    private fun adjustZoom(delta: Float): Float {
        val next = (currentZoom + delta).coerceIn(1.0f, maxZoomRatio)
        currentZoom = next
        _zoomRatio.value = next
        applyRepeatingRequest()
        return next
    }

    /**
     * Captures a full upright JPEG photo from the live camera stream in the background
     * without interrupting voice audio. Calls onComplete(savedSuccessfully).
     */
    fun capturePhoto(
        context: Context,
        onFrame: (ByteArray) -> Unit,
        onComplete: (Boolean) -> Unit
    ) {
        val ctx = context.applicationContext
        if (!hasPermission(ctx)) {
            onComplete(false)
            return
        }
        pendingPhotoCallback = onComplete
        if (!_isCameraOn.value) {
            _userPausedCamera.value = false
            val started = startInternal(ctx, _isFrontCamera.value, onFrame)
            if (!started) {
                pendingPhotoCallback = null
                onComplete(false)
            }
        }
    }

    /**
     * Starts background video-only MP4 recording on the live Camera2 session so microphone audio
     * stays dedicated to the voice conversation without cutting out.
     */
    fun startVideoRecording(
        context: Context,
        onFrame: (ByteArray) -> Unit
    ): Boolean {
        val ctx = context.applicationContext
        if (!hasPermission(ctx)) return false
        synchronized(lock) {
            if (_isRecordingVideo.value) return true
        }
        if (!_isCameraOn.value || cameraDevice == null || imageReader == null) {
            _userPausedCamera.value = false
            pendingStartVideo = true
            val started = startInternal(ctx, _isFrontCamera.value, onFrame)
            if (!started) pendingStartVideo = false
            return started
        }
        val camera = cameraDevice ?: return false
        val reader = imageReader ?: return false
        val handler = backgroundHandler ?: return false

        return try {
            val recorder = prepareVideoRecorder(ctx, activeSize) ?: return false
            synchronized(lock) {
                mediaRecorder = recorder
                _isRecordingVideo.value = true
            }
            createCaptureSession(camera, reader, recorder.surface, handler, startRecorderOnReady = true)
            true
        } catch (_: Throwable) {
            cleanupVideoRecorder(discard = true)
            false
        }
    }

    /**
     * Stops active background video recording cleanly and publishes the MP4 into Gallery/Movies.
     */
    fun stopVideoRecording(): Boolean {
        val wasRecording: Boolean
        synchronized(lock) {
            wasRecording = _isRecordingVideo.value || mediaRecorder != null
        }
        if (!wasRecording) return false

        cleanupVideoRecorder(discard = false)

        val camera = cameraDevice
        val reader = imageReader
        val handler = backgroundHandler
        if (camera != null && reader != null && handler != null && !_userPausedCamera.value) {
            createCaptureSession(camera, reader, null, handler, startRecorderOnReady = false)
        }
        return true
    }

    fun stop() {
        stopInternal()
    }

    @SuppressLint("MissingPermission")
    private fun startInternal(
        ctx: Context,
        front: Boolean,
        onFrame: (ByteArray) -> Unit
    ): Boolean {
        synchronized(lock) {
            if (_isCameraOn.value && activeFront == front && cameraDevice != null) {
                activeCallback = onFrame
                return true
            }
            if (isStarting) return true
            isStarting = true
            appContext = ctx
            activeCallback = onFrame
            activeFront = front
        }

        val cm = ctx.getSystemService(CameraManager::class.java) ?: run {
            synchronized(lock) { isStarting = false }
            return false
        }

        val selected = selectCamera(cm, front) ?: run {
            synchronized(lock) { isStarting = false }
            return false
        }

        val chosenCameraId = selected.first
        val chosenChars = selected.second
        activeFront = chosenChars.get(CameraCharacteristics.LENS_FACING) ==
            CameraCharacteristics.LENS_FACING_FRONT
        _isFrontCamera.value = activeFront
        sensorOrientation = chosenChars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        activeArraySize = chosenChars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        maxZoomRatio = readMaxZoom(chosenChars)
        currentZoom = currentZoom.coerceIn(1.0f, maxZoomRatio)
        _zoomRatio.value = currentZoom

        val streamMap = chosenChars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val previewSize = chooseSize(streamMap?.getOutputSizes(ImageFormat.YUV_420_888))
        activeSize = previewSize

        ensureBackgroundThread()
        val handler = backgroundHandler ?: run {
            synchronized(lock) { isStarting = false }
            return false
        }

        closeCameraObjectsLocked()

        val reader = ImageReader.newInstance(
            previewSize.width,
            previewSize.height,
            ImageFormat.YUV_420_888,
            2
        ).apply {
            setOnImageAvailableListener({ r ->
                val image = runCatching { r.acquireLatestImage() }.getOrNull()
                    ?: return@setOnImageAvailableListener
                try {
                    val photoCb = pendingPhotoCallback
                    if (photoCb != null) {
                        pendingPhotoCallback = null
                        val fullJpeg = imageToUprightJpeg(
                            context = ctx,
                            image = image,
                            sensorOrientationDeg = sensorOrientation,
                            mirrorHorizontal = activeFront,
                            maxSidePx = Int.MAX_VALUE,
                            quality = PHOTO_JPEG_QUALITY
                        )
                        val saved = fullJpeg != null && savePhotoToGallery(ctx, fullJpeg)
                        photoCb(saved)
                    }

                    val weak = isWeakNetwork(ctx)
                    val intervalMs = if (weak) WEAK_NET_INTERVAL_MS else NORMAL_INTERVAL_MS
                    val now = System.currentTimeMillis()
                    if (now - lastFrameSentMs < intervalMs) return@setOnImageAvailableListener
                    if (_userPausedCamera.value) return@setOnImageAvailableListener
                    val cb = activeCallback ?: return@setOnImageAvailableListener

                    val jpeg = imageToUprightJpeg(
                        context = ctx,
                        image = image,
                        sensorOrientationDeg = sensorOrientation,
                        mirrorHorizontal = activeFront,
                        maxSidePx = if (weak) WEAK_NET_MAX_SIDE else NORMAL_MAX_SIDE,
                        quality = if (weak) WEAK_NET_JPEG_QUALITY else NORMAL_JPEG_QUALITY
                    )
                    if (jpeg != null && jpeg.isNotEmpty()) {
                        lastFrameSentMs = now
                        cb(jpeg)
                    }
                } finally {
                    runCatching { image.close() }
                }
            }, handler)
        }
        imageReader = reader

        return try {
            cm.openCamera(
                chosenCameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        synchronized(lock) {
                            if (_userPausedCamera.value || activeCallback == null) {
                                isStarting = false
                                pendingStartVideo = false
                                runCatching { camera.close() }
                                return
                            }
                            cameraDevice = camera
                        }
                        if (pendingStartVideo) {
                            pendingStartVideo = false
                            val recorder = prepareVideoRecorder(ctx, activeSize)
                            if (recorder != null) {
                                synchronized(lock) {
                                    mediaRecorder = recorder
                                    _isRecordingVideo.value = true
                                }
                                createCaptureSession(camera, reader, recorder.surface, handler, startRecorderOnReady = true)
                                return
                            }
                        }
                        createCaptureSession(camera, reader, null, handler, startRecorderOnReady = false)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        cleanupVideoRecorder(discard = false)
                        synchronized(lock) {
                            isStarting = false
                            _isCameraOn.value = false
                            if (cameraDevice === camera) cameraDevice = null
                        }
                        runCatching { camera.close() }
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        cleanupVideoRecorder(discard = true)
                        synchronized(lock) {
                            isStarting = false
                            _isCameraOn.value = false
                            if (cameraDevice === camera) cameraDevice = null
                        }
                        runCatching { camera.close() }
                    }
                },
                handler
            )
            true
        } catch (_: Throwable) {
            synchronized(lock) {
                isStarting = false
                _isCameraOn.value = false
            }
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun createCaptureSession(
        camera: CameraDevice,
        reader: ImageReader,
        recordSurface: Surface?,
        handler: Handler,
        startRecorderOnReady: Boolean
    ) {
        try {
            val targets = buildList {
                add(reader.surface)
                if (recordSurface != null) add(recordSurface)
            }
            val template = if (recordSurface != null) {
                CameraDevice.TEMPLATE_RECORD
            } else {
                CameraDevice.TEMPLATE_PREVIEW
            }
            val requestBuilder = camera.createCaptureRequest(template).apply {
                targets.forEach { addTarget(it) }
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                applyZoomToBuilder(this)
            }
            camera.createCaptureSession(
                targets,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        synchronized(lock) {
                            if (cameraDevice !== camera || _userPausedCamera.value) {
                                isStarting = false
                                runCatching { session.close() }
                                return
                            }
                            captureSession = session
                        }
                        runCatching {
                            session.setRepeatingRequest(requestBuilder.build(), null, handler)
                            if (startRecorderOnReady) {
                                runCatching { mediaRecorder?.start() }.onFailure {
                                    cleanupVideoRecorder(discard = true)
                                }
                            }
                            synchronized(lock) {
                                isStarting = false
                                _isCameraOn.value = true
                            }
                        }.onFailure {
                            if (startRecorderOnReady) cleanupVideoRecorder(discard = true)
                            synchronized(lock) {
                                isStarting = false
                                _isCameraOn.value = false
                            }
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        if (startRecorderOnReady) cleanupVideoRecorder(discard = true)
                        synchronized(lock) {
                            isStarting = false
                            _isCameraOn.value = false
                        }
                    }
                },
                handler
            )
        } catch (_: Throwable) {
            if (startRecorderOnReady) cleanupVideoRecorder(discard = true)
            synchronized(lock) {
                isStarting = false
                _isCameraOn.value = false
            }
        }
    }

    private fun applyRepeatingRequest() {
        val camera = cameraDevice ?: return
        val session = captureSession ?: return
        val reader = imageReader ?: return
        val handler = backgroundHandler ?: return
        val recorderSurface = runCatching {
            if (_isRecordingVideo.value) mediaRecorder?.surface else null
        }.getOrNull()
        runCatching {
            val template = if (recorderSurface != null) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val builder = camera.createCaptureRequest(template).apply {
                addTarget(reader.surface)
                if (recorderSurface != null) addTarget(recorderSurface)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                applyZoomToBuilder(this)
            }
            session.setRepeatingRequest(builder.build(), null, handler)
        }
    }

    private fun applyZoomToBuilder(builder: CaptureRequest.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, currentZoom)
        } else {
            val active = activeArraySize ?: return
            val cropW = (active.width() / currentZoom).roundToInt().coerceAtLeast(1)
            val cropH = (active.height() / currentZoom).roundToInt().coerceAtLeast(1)
            val left = active.left + (active.width() - cropW) / 2
            val top = active.top + (active.height() - cropH) / 2
            builder.set(CaptureRequest.SCALER_CROP_REGION, Rect(left, top, left + cropW, top + cropH))
        }
    }

    private fun readMaxZoom(chars: CameraCharacteristics): Float {
        val upper = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.upper ?: 4.0f
        } else {
            chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 4.0f
        }
        return upper.coerceIn(1.5f, 8.0f)
    }

    @Suppress("DEPRECATION")
    private fun prepareVideoRecorder(ctx: Context, size: Size): MediaRecorder? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "Joya_$stamp.mp4"
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(ctx)
        } else {
            MediaRecorder()
        }
        val orientationHint = computeDeviceRelativeRotation(ctx, sensorOrientation, activeFront)
        try {
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoEncodingBitRate(2_500_000)
            recorder.setVideoFrameRate(30)
            recorder.setVideoSize(size.width, size.height)
            recorder.setOrientationHint(orientationHint)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Joya")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("MediaStore insert failed")
                val pfd = ctx.contentResolver.openFileDescriptor(uri, "rw")
                    ?: throw IllegalStateException("Video FD unavailable")
                videoMediaUri = uri
                videoPfd = pfd
                recorder.setOutputFile(pfd.fileDescriptor)
            } else {
                val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: ctx.filesDir
                val file = File(dir, filename)
                videoFallbackFile = file
                recorder.setOutputFile(file.absolutePath)
            }
            recorder.prepare()
            return recorder
        } catch (_: Throwable) {
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
            runCatching { videoPfd?.close() }
            videoPfd = null
            videoMediaUri?.let { uri -> runCatching { ctx.contentResolver.delete(uri, null, null) } }
            videoMediaUri = null
            videoFallbackFile?.delete()
            videoFallbackFile = null
            return null
        }
    }

    private fun cleanupVideoRecorder(discard: Boolean) {
        val recorder: MediaRecorder?
        val pfd: ParcelFileDescriptor?
        val uri: Uri?
        val file: File?
        val ctx = appContext
        synchronized(lock) {
            recorder = mediaRecorder
            mediaRecorder = null
            pfd = videoPfd
            videoPfd = null
            uri = videoMediaUri
            videoMediaUri = null
            file = videoFallbackFile
            videoFallbackFile = null
            _isRecordingVideo.value = false
        }
        if (recorder != null) {
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        runCatching { pfd?.close() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri != null && ctx != null) {
            if (discard) {
                runCatching { ctx.contentResolver.delete(uri, null, null) }
            } else {
                val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                runCatching { ctx.contentResolver.update(uri, done, null, null) }
            }
        }
        if (discard && file != null) {
            runCatching { file.delete() }
        }
    }

    private fun savePhotoToGallery(ctx: Context, jpegBytes: ByteArray): Boolean = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "Joya_$stamp.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Joya")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(jpegBytes) } ?: return false
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            ctx.contentResolver.update(uri, done, null, null)
            true
        } else {
            val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: ctx.filesDir
            File(dir, filename).writeBytes(jpegBytes)
            true
        }
    }.getOrDefault(false)

    private fun isWeakNetwork(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(network) ?: return true
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return true
        val downKbps = caps.linkDownstreamBandwidthKbps
        val onWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        (downKbps in 1..1_200) || (!onWifi && downKbps in 1..2_500)
    }.getOrDefault(false)

    private fun stopInternal() {
        cleanupVideoRecorder(discard = false)
        synchronized(lock) {
            isStarting = false
            activeCallback = null
            pendingPhotoCallback = null
            pendingStartVideo = false
            _isCameraOn.value = false
            closeCameraObjectsLocked()
            quitBackgroundThreadLocked()
        }
    }

    private fun closeCameraObjectsLocked() {
        runCatching { captureSession?.stopRepeating() }
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
    }

    private fun ensureBackgroundThread() {
        synchronized(lock) {
            if (handlerThread != null && backgroundHandler != null) return
            val thread = HandlerThread("LiaLiveCamera").apply { start() }
            handlerThread = thread
            backgroundHandler = Handler(thread.looper)
        }
    }

    private fun quitBackgroundThreadLocked() {
        val thread = handlerThread
        handlerThread = null
        backgroundHandler = null
        thread?.quitSafely()
    }

    private fun selectCamera(
        cm: CameraManager,
        preferFront: Boolean
    ): Pair<String, CameraCharacteristics>? {
        val preferredFacing = if (preferFront) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        val ids = runCatching { cm.cameraIdList }.getOrNull().orEmpty()
        if (ids.isEmpty()) return null
        var fallback: Pair<String, CameraCharacteristics>? = null
        for (id in ids) {
            val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            if (fallback == null) fallback = id to chars
            if (chars.get(CameraCharacteristics.LENS_FACING) == preferredFacing) {
                return id to chars
            }
        }
        return fallback
    }

    private fun chooseSize(choices: Array<Size>?): Size {
        if (choices.isNullOrEmpty()) return Size(640, 480)
        val reasonable = choices.filter { it.width in 480..1280 && it.height in 360..960 }
        val pool = if (reasonable.isNotEmpty()) reasonable else choices.toList()
        return pool.minByOrNull { abs(it.width * it.height - TARGET_WIDTH * TARGET_HEIGHT) }
            ?: Size(640, 480)
    }

    private fun computeDeviceRelativeRotation(
        context: Context,
        sensorOrientationDeg: Int,
        isFront: Boolean
    ): Int {
        val displayRotation = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.rotation ?: Surface.ROTATION_0
        val deviceDeg = when (displayRotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (isFront) {
            (sensorOrientationDeg + deviceDeg) % 360
        } else {
            (sensorOrientationDeg - deviceDeg + 360) % 360
        }
    }

    private fun imageToUprightJpeg(
        context: Context,
        image: Image,
        sensorOrientationDeg: Int,
        mirrorHorizontal: Boolean,
        maxSidePx: Int,
        quality: Int
    ): ByteArray? = runCatching {
        val width = image.width
        val height = image.height
        val nv21 = yuv420ToNv21(image) ?: return null
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val rawOut = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, width, height), 85, rawOut)
        val rawBytes = rawOut.toByteArray()
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null

        val rotateDeg = computeDeviceRelativeRotation(context, sensorOrientationDeg, mirrorHorizontal)
        val matrix = Matrix().apply {
            if (rotateDeg != 0) postRotate(rotateDeg.toFloat())
            if (mirrorHorizontal) postScale(-1f, 1f)
        }
        val transformed = if (!matrix.isIdentity) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }

        val maxSide = max(transformed.width, transformed.height)
        val scaled = if (maxSide > maxSidePx) {
            val scale = maxSidePx.toFloat() / maxSide.toFloat()
            val nw = (transformed.width * scale).toInt().coerceAtLeast(1)
            val nh = (transformed.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(transformed, nw, nh, true)
                .also { if (it !== transformed) transformed.recycle() }
        } else {
            transformed
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        scaled.recycle()
        out.toByteArray()
    }.getOrNull()

    private fun yuv420ToNv21(image: Image): ByteArray? {
        val width = image.width
        val height = image.height
        val yPlane = image.planes.getOrNull(0) ?: return null
        val uPlane = image.planes.getOrNull(1) ?: return null
        val vPlane = image.planes.getOrNull(2) ?: return null

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val nv21 = ByteArray(width * height + (width * height) / 2)
        var pos = 0

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        if (yRowStride == width && yPixelStride == 1) {
            yBuffer.rewind()
            yBuffer.get(nv21, 0, width * height)
            pos = width * height
        } else {
            for (row in 0 until height) {
                val rowStart = row * yRowStride
                for (col in 0 until width) {
                    nv21[pos++] = yBuffer.get(rowStart + col * yPixelStride)
                }
            }
        }

        val chromaHeight = height / 2
        val chromaWidth = width / 2
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride

        for (row in 0 until chromaHeight) {
            val vRowStart = row * vRowStride
            val uRowStart = row * uRowStride
            for (col in 0 until chromaWidth) {
                nv21[pos++] = vBuffer.get(vRowStart + col * vPixelStride)
                nv21[pos++] = uBuffer.get(uRowStart + col * uPixelStride)
            }
        }
        return nv21
    }
}
