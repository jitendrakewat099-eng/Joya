package com.Lia.assistant.voice

import android.Manifest
import android.annotation.SuppressLint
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
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class CameraVoiceCommand {
    OFF,
    ON,
    FRONT,
    BACK
}

/**
 * Pure-Kotlin parser for Hindi, Hinglish, and English live camera commands.
 */
object CameraCommandParser {
    fun parse(rawText: String): CameraVoiceCommand? {
        val text = rawText.trim().lowercase(Locale.ROOT)
            .replace(Regex("[?.,!।\"'():;]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isEmpty()) return null

        val offPhrases = listOf(
            "कैमरा देखना बंद",
            "कैमरा बंद",
            "देखना बंद",
            "कैमरा ऑफ",
            "मत देखो",
            "camera band",
            "camera off",
            "stop camera",
            "turn off camera",
            "close camera",
            "stop looking",
            "don't look",
            "dont look",
            "do not look",
            "mat dekho"
        )
        if (offPhrases.any { text.contains(it) }) return CameraVoiceCommand.OFF

        val backPhrases = listOf(
            "पीछे वाला कैमरा",
            "पीछे का कैमरा",
            "बैक कैमरा",
            "पिछला कैमरा",
            "back camera",
            "rear camera",
            "piche wala camera",
            "peeche wala camera",
            "piche ka camera"
        )
        if (backPhrases.any { text.contains(it) }) return CameraVoiceCommand.BACK

        val frontPhrases = listOf(
            "आगे वाला कैमरा",
            "आगे का कैमरा",
            "फ्रंट कैमरा",
            "फ़्रंट कैमरा",
            "सेल्फी कैमरा",
            "सेल्फ़ी कैमरा",
            "front camera",
            "selfie camera",
            "aage wala camera",
            "aage ka camera"
        )
        if (frontPhrases.any { text.contains(it) }) return CameraVoiceCommand.FRONT

        val onPhrases = listOf(
            "कैमरा चालू",
            "कैमरा ऑन",
            "कैमरा खोलो",
            "कैमरे से देखो",
            "camera chalu",
            "camera on",
            "start camera",
            "turn on camera",
            "open camera",
            "look at me",
            "start looking"
        )
        if (onPhrases.any { text.contains(it) }) return CameraVoiceCommand.ON

        return null
    }
}

/**
 * Lightweight, privacy-first Camera2 frame streamer.
 * - Captures low-resolution JPEG frames (~1 fps) strictly in memory.
 * - Never writes frames to disk, cache, or conversation history.
 * - Defaults to the front camera for live conversation and switches to back on request.
 */
object LiveCameraController {
    private const val FRAME_INTERVAL_MS = 1_000L
    private const val MAX_DIMENSION_PX = 512
    private const val JPEG_QUALITY = 70
    private const val TARGET_WIDTH = 640
    private const val TARGET_HEIGHT = 480

    private val lock = Any()

    private val _isCameraOn = MutableStateFlow(false)
    val isCameraOn: StateFlow<Boolean> = _isCameraOn.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _userPausedCamera = MutableStateFlow(false)
    val userPausedCamera: StateFlow<Boolean> = _userPausedCamera.asStateFlow()

    private var handlerThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var activeCallback: ((ByteArray) -> Unit)? = null
    private var appContext: Context? = null
    private var sensorOrientation = 0
    private var activeFront = true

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
    }

    fun startIfAllowed(
        context: Context,
        onFrame: (ByteArray) -> Unit
    ): Boolean {
        val ctx = context.applicationContext
        if (_userPausedCamera.value) return false
        if (!hasPermission(ctx)) return false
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

    fun switchLens(
        context: Context,
        front: Boolean,
        onFrame: (ByteArray) -> Unit
    ): Boolean {
        val ctx = context.applicationContext
        _isFrontCamera.value = front
        _userPausedCamera.value = false
        if (!hasPermission(ctx)) return false
        stopInternal()
        return startInternal(ctx, front, onFrame)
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

        val streamMap = chosenChars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val previewSize = chooseSize(
            streamMap?.getOutputSizes(ImageFormat.YUV_420_888)
        )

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
                val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                try {
                    val now = System.currentTimeMillis()
                    if (now - lastFrameSentMs < FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                    if (_userPausedCamera.value) return@setOnImageAvailableListener
                    val cb = activeCallback ?: return@setOnImageAvailableListener
                    val jpeg = imageToUprightJpeg(
                        context = ctx,
                        image = image,
                        sensorOrientationDeg = sensorOrientation,
                        mirrorHorizontal = activeFront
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
                                runCatching { camera.close() }
                                return
                            }
                            cameraDevice = camera
                        }
                        createCaptureSession(camera, reader, handler)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        synchronized(lock) {
                            isStarting = false
                            _isCameraOn.value = false
                            if (cameraDevice === camera) cameraDevice = null
                        }
                        runCatching { camera.close() }
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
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
        handler: Handler
    ) {
        try {
            val requestBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(reader.surface)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }
            camera.createCaptureSession(
                listOf(reader.surface),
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
                            synchronized(lock) {
                                isStarting = false
                                _isCameraOn.value = true
                            }
                        }.onFailure {
                            synchronized(lock) {
                                isStarting = false
                                _isCameraOn.value = false
                            }
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        synchronized(lock) {
                            isStarting = false
                            _isCameraOn.value = false
                        }
                    }
                },
                handler
            )
        } catch (_: Throwable) {
            synchronized(lock) {
                isStarting = false
                _isCameraOn.value = false
            }
        }
    }

    private fun stopInternal() {
        synchronized(lock) {
            isStarting = false
            activeCallback = null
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
        if (choices.isNullOrEmpty()) return Size(TARGET_WIDTH, TARGET_HEIGHT)
        val reasonable = choices.filter { it.width in 320..960 && it.height in 240..720 }
        val pool = if (reasonable.isNotEmpty()) reasonable else choices.toList()
        return pool.minByOrNull { abs(it.width * it.height - TARGET_WIDTH * TARGET_HEIGHT) }
            ?: Size(TARGET_WIDTH, TARGET_HEIGHT)
    }

    private fun imageToUprightJpeg(
        context: Context,
        image: Image,
        sensorOrientationDeg: Int,
        mirrorHorizontal: Boolean
    ): ByteArray? = runCatching {
        val width = image.width
        val height = image.height
        val nv21 = yuv420ToNv21(image) ?: return null
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val rawOut = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, width, height), 80, rawOut)
        val rawBytes = rawOut.toByteArray()
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null

        val displayRotation = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.rotation ?: Surface.ROTATION_0
        val deviceDeg = when (displayRotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        val rotateDeg = if (mirrorHorizontal) {
            (sensorOrientationDeg + deviceDeg) % 360
        } else {
            (sensorOrientationDeg - deviceDeg + 360) % 360
        }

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
        val scaled = if (maxSide > MAX_DIMENSION_PX) {
            val scale = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
            val nw = (transformed.width * scale).toInt().coerceAtLeast(1)
            val nh = (transformed.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(transformed, nw, nh, true)
                .also { if (it !== transformed) transformed.recycle() }
        } else {
            transformed
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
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

        // Copy Y plane row by row respecting rowStride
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

        // Copy V and U interleaved for NV21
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
