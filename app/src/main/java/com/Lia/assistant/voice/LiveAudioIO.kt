package com.Lia.assistant.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.sqrt

class LiveAudioIO(
    private val onMicChunk: (ByteArray) -> Unit,
    private val onMicAmplitude: (Float) -> Unit,
    private val context: Context? = null
) {
    companion object {
        const val MIC_SAMPLE_RATE = 16_000
        const val PLAYBACK_SAMPLE_RATE = 24_000
        const val MIC_CHUNK_BYTES = 2048
        const val SPEECH_CLARITY_GAIN = 1.22f
        /** RMS threshold above which nearby user speech breaks through while speaker echo stays muted. */
        const val ECHO_GATE_THRESHOLD_RMS = 0.045f
        /** Keep echo gate engaged briefly after playback drains to block trailing speaker reverb. */
        const val ECHO_GATE_TAIL_MS = 300L
        private const val MAX_PLAYBACK_QUEUE_CHUNKS = 400
        private const val MAX_CONSECUTIVE_MIC_ERRORS = 8
        private const val LOW_BW_BATCH_COUNT = 3
        private const val LOW_BW_SILENCE_RMS = 0.0028f
        private const val LOW_BW_KEEPALIVE_MS = 650L
        private const val LOW_BW_PREBUFFER_CHUNKS = 3
        private const val LOW_BW_PREBUFFER_MAX_WAIT_MS = 300L

        /**
         * Returns true when a captured mic frame should be forwarded as real audio
         * rather than replaced with silence to suppress speaker echo.
         */
        fun shouldForwardMicFrame(
            rmsLevel: Float,
            nowMs: Long,
            lastPlaybackMs: Long,
            hasQueuedAudio: Boolean,
            thresholdRms: Float = ECHO_GATE_THRESHOLD_RMS,
            tailMs: Long = ECHO_GATE_TAIL_MS
        ): Boolean {
            val isEchoWindow = hasQueuedAudio || (lastPlaybackMs > 0L && (nowMs - lastPlaybackMs) <= tailMs)
            return !isEchoWindow || rmsLevel >= thresholdRms
        }

        /**
         * Applies gentle gain with soft clamping so spoken output sounds louder and clearer without clipping.
         */
        fun applySpeechClarityGain(pcm16LittleEndian: ByteArray, gain: Float = SPEECH_CLARITY_GAIN): ByteArray {
            if (pcm16LittleEndian.size < 2 || gain <= 1.0f) return pcm16LittleEndian
            val out = pcm16LittleEndian.copyOf()
            var i = 0
            while (i + 1 < out.size) {
                val low = out[i].toInt() and 0xFF
                val high = out[i + 1].toInt()
                val sample = (high shl 8) or low
                val boosted = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[i] = (boosted and 0xFF).toByte()
                out[i + 1] = ((boosted shr 8) and 0xFF).toByte()
                i += 2
            }
            return out
        }

        fun rms(pcm16LittleEndian: ByteArray, length: Int = pcm16LittleEndian.size): Float {
            val sampleCount = length / 2
            if (sampleCount <= 0) return 0f
            var sumSq = 0.0
            var i = 0
            while (i + 1 < length) {
                val low = pcm16LittleEndian[i].toInt() and 0xFF
                val high = pcm16LittleEndian[i + 1].toInt()
                val sample = (high shl 8) or low
                val norm = sample / 32768.0
                sumSq += norm * norm
                i += 2
            }
            return sqrt(sumSq / sampleCount).toFloat().coerceIn(0f, 1f)
        }
    }

    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null
    private var micThread: Thread? = null

    @Volatile
    private var recording = false

    @Volatile
    var isMicHealthy: Boolean = false
        private set

    @Volatile
    var lowBandwidthMode: Boolean = false

    private var audioTrack: AudioTrack? = null
    private val trackLock = Any()
    private val playbackQueue = LinkedBlockingQueue<ByteArray>(MAX_PLAYBACK_QUEUE_CHUNKS)
    private var playbackThread: Thread? = null

    @Volatile
    private var playbackRunning = false

    @Volatile
    private var volume = 1.0f

    @Volatile
    private var lastPlaybackMs = 0L

    private var savedAudioMode: Int? = null

    @Suppress("DEPRECATION")
    private fun enterCommunicationMode() {
        val ctx = context?.applicationContext ?: return
        if (savedAudioMode != null) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        runCatching {
            savedAudioMode = am.mode
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = am.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    am.setCommunicationDevice(speaker)
                }
            } else {
                am.isSpeakerphoneOn = true
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreAudioMode() {
        val ctx = context?.applicationContext ?: return
        val previous = savedAudioMode ?: return
        savedAudioMode = null
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                am.isSpeakerphoneOn = false
            }
            am.mode = previous
        }
    }

    @SuppressLint("MissingPermission")
    fun startMic(): Boolean {
        if (recording && isMicHealthy) return true
        if (recording && !isMicHealthy) stopMic()
        enterCommunicationMode()

        val minBuf = AudioRecord.getMinBufferSize(
            MIC_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val bufferSize = max(minBuf * 2, 8192)

        // Prioritize VOICE_COMMUNICATION so hardware AcousticEchoCanceler references speaker playback.
        val candidateSources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        var recorder: AudioRecord? = null
        for (source in candidateSources) {
            val attempt = runCatching {
                AudioRecord(
                    source,
                    MIC_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()
            if (attempt != null && attempt.state == AudioRecord.STATE_INITIALIZED) {
                recorder = attempt
                break
            } else {
                runCatching { attempt?.release() }
            }
        }
        val activeRecorder = recorder ?: return false

        val sessionId = activeRecorder.audioSessionId
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (AutomaticGainControl.isAvailable()) {
                agc = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }
        }

        audioRecord = activeRecorder
        val started = runCatching { activeRecorder.startRecording() }.isSuccess
        if (!started || activeRecorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            runCatching { activeRecorder.release() }
            audioRecord = null
            isMicHealthy = false
            return false
        }

        recording = true
        isMicHealthy = true

        micThread = Thread({
            val buf = ByteArray(MIC_CHUNK_BYTES)
            val batch = java.io.ByteArrayOutputStream(MIC_CHUNK_BYTES * LOW_BW_BATCH_COUNT)
            var batchCount = 0
            var lastSentMs = System.currentTimeMillis()
            var consecutiveErrors = 0
            while (recording) {
                val read = runCatching { activeRecorder.read(buf, 0, buf.size) }.getOrDefault(-1)
                if (read > 0) {
                    consecutiveErrors = 0
                    val chunk = buf.copyOf(read)
                    val level = rms(chunk, read)
                    onMicAmplitude(level)

                    val now = System.currentTimeMillis()
                    val passRealAudio = shouldForwardMicFrame(
                        rmsLevel = level,
                        nowMs = now,
                        lastPlaybackMs = lastPlaybackMs,
                        hasQueuedAudio = playbackQueue.isNotEmpty()
                    )
                    val gatedChunk = if (passRealAudio) chunk else ByteArray(read)

                    if (!lowBandwidthMode) {
                        if (batchCount > 0) {
                            onMicChunk(batch.toByteArray())
                            batch.reset()
                            batchCount = 0
                        }
                        onMicChunk(gatedChunk)
                        lastSentMs = now
                    } else {
                        val isQuiet = !passRealAudio || level < LOW_BW_SILENCE_RMS
                        if (isQuiet && batchCount == 0 && (now - lastSentMs) < LOW_BW_KEEPALIVE_MS) {
                            // Save upstream bandwidth during silence on 1-2 bar connections.
                            continue
                        }
                        batch.write(gatedChunk, 0, gatedChunk.size)
                        batchCount++
                        if (batchCount >= LOW_BW_BATCH_COUNT || (isQuiet && (now - lastSentMs) >= LOW_BW_KEEPALIVE_MS)) {
                            onMicChunk(batch.toByteArray())
                            batch.reset()
                            batchCount = 0
                            lastSentMs = now
                        }
                    }
                } else if (read < 0) {
                    consecutiveErrors++
                    if (read == AudioRecord.ERROR_DEAD_OBJECT || consecutiveErrors >= MAX_CONSECUTIVE_MIC_ERRORS) {
                        isMicHealthy = false
                        recording = false
                        break
                    }
                    runCatching { Thread.sleep(25) }
                }
            }
        }, "LiaMicCapture").apply {
            priority = Thread.MAX_PRIORITY - 1
            start()
        }
        return true
    }

    fun stopMic() {
        recording = false
        isMicHealthy = false
        val thread = micThread
        micThread = null
        runCatching { thread?.join(300) }
        runCatching { aec?.release() }; aec = null
        runCatching { ns?.release() }; ns = null
        runCatching { agc?.release() }; agc = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    private fun ensurePlaybackThread() {
        if (playbackRunning && playbackThread?.isAlive == true) return
        playbackRunning = true
        playbackThread = Thread({
            var needsPrebuffer = true
            while (playbackRunning) {
                val chunk = try {
                    playbackQueue.poll(100, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    continue
                }
                if (chunk == null) {
                    needsPrebuffer = true
                    continue
                }

                // On 1-2 bar slow connections, wait briefly for a tiny cushion so audio plays smoothly without breaking.
                if (lowBandwidthMode && needsPrebuffer) {
                    val startWait = System.currentTimeMillis()
                    while (playbackRunning &&
                        playbackQueue.size + 1 < LOW_BW_PREBUFFER_CHUNKS &&
                        (System.currentTimeMillis() - startWait) < LOW_BW_PREBUFFER_MAX_WAIT_MS
                    ) {
                        runCatching { Thread.sleep(25) }
                    }
                    needsPrebuffer = false
                } else {
                    needsPrebuffer = false
                }

                synchronized(trackLock) {
                    val track = ensureAudioTrackLocked() ?: return@synchronized
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                        runCatching { track.play() }
                    }
                    runCatching {
                        lastPlaybackMs = System.currentTimeMillis()
                        track.write(chunk, 0, chunk.size, AudioTrack.WRITE_BLOCKING)
                        lastPlaybackMs = System.currentTimeMillis()
                    }
                }
            }
        }, "LiaAudioPlayback").apply {
            priority = Thread.MAX_PRIORITY - 1
            isDaemon = true
            start()
        }
    }

    private fun ensureAudioTrackLocked(): AudioTrack? {
        audioTrack?.let {
            if (it.state == AudioTrack.STATE_INITIALIZED) return it
            runCatching { it.release() }
            audioTrack = null
        }
        val minBuf = AudioTrack.getMinBufferSize(
            PLAYBACK_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(PLAYBACK_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 3)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return null
        track.setVolume(volume)
        track.play()
        audioTrack = track
        return track
    }

    /**
     * Non-blocking enqueue so OkHttp's WebSocket reader thread never stalls or deadlocks on AudioTrack.write.
     */
    fun playChunk(bytes: ByteArray): Float {
        if (bytes.isEmpty()) return 0f
        val boosted = applySpeechClarityGain(bytes)
        ensurePlaybackThread()
        if (!playbackQueue.offer(boosted)) {
            playbackQueue.poll()
            playbackQueue.offer(boosted)
        }
        return rms(boosted)
    }

    fun flushPlayback() {
        playbackQueue.clear()
        synchronized(trackLock) {
            val track = audioTrack ?: return
            runCatching {
                track.pause()
                track.flush()
                track.play()
            }
        }
    }

    fun setVolume(newVolume: Float) {
        val clamped = newVolume.coerceIn(0f, 1f)
        volume = clamped
        synchronized(trackLock) {
            runCatching { audioTrack?.setVolume(clamped) }
        }
    }

    fun release() {
        stopMic()
        playbackRunning = false
        playbackQueue.clear()
        val pThread = playbackThread
        playbackThread = null
        runCatching { pThread?.interrupt() }
        runCatching { pThread?.join(300) }
        synchronized(trackLock) {
            runCatching { audioTrack?.stop() }
            runCatching { audioTrack?.release() }
            audioTrack = null
        }
        restoreAudioMode()
    }
}
