package com.Lia.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import kotlin.math.max
import kotlin.math.sqrt

class LiveAudioIO(
    private val onMicChunk: (ByteArray) -> Unit,
    private val onMicAmplitude: (Float) -> Unit
) {
    companion object {
        const val MIC_SAMPLE_RATE = 16_000
        const val PLAYBACK_SAMPLE_RATE = 24_000
        const val MIC_CHUNK_BYTES = 2048
        const val SPEECH_CLARITY_GAIN = 1.22f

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

    private var audioTrack: AudioTrack? = null
    private val trackLock = Any()

    @Volatile
    private var volume = 1.0f

    @SuppressLint("MissingPermission")
    fun startMic(): Boolean {
        if (recording) return true
        val minBuf = AudioRecord.getMinBufferSize(
            MIC_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val bufferSize = max(minBuf, 4096)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MIC_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        }.getOrNull() ?: return false

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        val sessionId = recorder.audioSessionId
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

        audioRecord = recorder
        recording = true
        recorder.startRecording()

        micThread = Thread({
            val buf = ByteArray(MIC_CHUNK_BYTES)
            while (recording) {
                val read = recorder.read(buf, 0, buf.size)
                if (read > 0) {
                    val chunk = buf.copyOf(read)
                    val level = rms(chunk, read)
                    onMicAmplitude(level)
                    onMicChunk(chunk)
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

    private fun ensureAudioTrackLocked(): AudioTrack? {
        audioTrack?.let { return it }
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
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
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
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return null
        track.setVolume(volume)
        track.play()
        audioTrack = track
        return track
    }

    fun playChunk(bytes: ByteArray): Float {
        if (bytes.isEmpty()) return 0f
        val boosted = applySpeechClarityGain(bytes)
        synchronized(trackLock) {
            val track = ensureAudioTrackLocked() ?: return 0f
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                runCatching { track.play() }
            }
            runCatching { track.write(boosted, 0, boosted.size, AudioTrack.WRITE_BLOCKING) }
        }
        return rms(boosted)
    }

    fun flushPlayback() {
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
        synchronized(trackLock) {
            runCatching { audioTrack?.stop() }
            runCatching { audioTrack?.release() }
            audioTrack = null
        }
    }
}
