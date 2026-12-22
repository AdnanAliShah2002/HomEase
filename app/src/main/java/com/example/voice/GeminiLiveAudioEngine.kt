package com.example.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private const val TAG = "GeminiLiveAudio"

/**
 * Full-duplex 16kHz PCM capture + 24kHz PCM playback engine for Gemini Live API.
 * Uses hardware AcousticEchoCanceler + VOICE_COMMUNICATION stream so barge-in works cleanly
 * without self-feedback loops, and supports sub-30ms AudioTrack.flush() on interruption.
 */
class GeminiLiveAudioEngine(
    context: Context,
    private val onCapturedPcm16k: (ByteArray) -> Unit,
    private val onAudioFocusLost: () -> Unit
) {
    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
        private const val INPUT_CHUNK_BYTES = 3200 // 100ms of 16kHz 16-bit mono PCM
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var focusRequest: AudioFocusRequest? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerState: Boolean = false

    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private val playbackQueue = Channel<ByteArray>(capacity = 128, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    @Volatile
    private var capturePaused = false

    @Volatile
    private var playbackMuted = false

    private val _inputRms = MutableStateFlow(0f)
    val inputRms: StateFlow<Float> = _inputRms.asStateFlow()

    private val _outputRms = MutableStateFlow(0f)
    val outputRms: StateFlow<Float> = _outputRms.asStateFlow()

    private val _isPlayingOutput = MutableStateFlow(false)
    val isPlayingOutput: StateFlow<Boolean> = _isPlayingOutput.asStateFlow()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            onAudioFocusLost()
        }
    }

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun startSessionAudio(): Boolean {
        if (!hasRecordPermission()) {
            Log.w(TAG, "RECORD_AUDIO permission missing")
            return false
        }
        requestVoiceAudioFocus()
        ensurePlaybackStarted()
        ensureCaptureStarted()
        return audioRecord != null
    }

    fun setMicPaused(paused: Boolean) {
        capturePaused = paused
        if (paused) _inputRms.value = 0f
    }

    fun setSpeakerMuted(muted: Boolean) {
        playbackMuted = muted
        if (muted) {
            interruptPlayback()
        }
    }

    fun enqueueOutputPcm24k(pcmBytes: ByteArray) {
        if (playbackMuted || pcmBytes.isEmpty()) return
        ensurePlaybackStarted()
        _outputRms.value = computeNormalizedRms(pcmBytes, pcmBytes.size)
        _isPlayingOutput.value = true
        playbackQueue.trySend(pcmBytes)
    }

    fun interruptPlayback() {
        while (playbackQueue.tryReceive().isSuccess) {
            // Drain stale buffered frames immediately for responsive barge-in
        }
        runCatching {
            audioTrack?.let { track ->
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.pause()
                    track.flush()
                    track.play()
                }
            }
        }
        _outputRms.value = 0f
        _isPlayingOutput.value = false
    }

    fun stopAll() {
        capturePaused = true
        captureJob?.cancel()
        captureJob = null
        runCatching { echoCanceler?.release() }
        runCatching { noiseSuppressor?.release() }
        echoCanceler = null
        noiseSuppressor = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null

        interruptPlayback()
        playbackJob?.cancel()
        playbackJob = null
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null

        _inputRms.value = 0f
        _outputRms.value = 0f
        _isPlayingOutput.value = false
        abandonVoiceAudioFocus()
    }

    @SuppressLint("MissingPermission")
    private fun ensureCaptureStarted() {
        if (audioRecord != null && captureJob?.isActive == true) return
        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(INPUT_CHUNK_BYTES * 2)

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord creation failed: ${e.message}")
            null
        } ?: return

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize")
            record.release()
            return
        }

        if (AcousticEchoCanceler.isAvailable()) {
            runCatching {
                echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }
        if (NoiseSuppressor.isAvailable()) {
            runCatching {
                noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }

        audioRecord = record
        capturePaused = false
        record.startRecording()

        captureJob = scope.launch {
            val buffer = ByteArray(INPUT_CHUNK_BYTES)
            while (isActive) {
                val read = try {
                    record.read(buffer, 0, buffer.size)
                } catch (_: Exception) {
                    -1
                }
                if (read > 0 && !capturePaused) {
                    val rms = computeNormalizedRms(buffer, read)
                    _inputRms.value = rms
                    onCapturedPcm16k(buffer.copyOf(read))
                } else if (capturePaused) {
                    _inputRms.value = 0f
                }
            }
        }
    }

    private fun ensurePlaybackStarted() {
        if (audioTrack != null && playbackJob?.isActive == true) return
        val minOut = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(9600)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(minOut * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.e(TAG, "AudioTrack creation failed: ${e.message}")
            null
        } ?: return

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return
        }

        audioTrack = track
        track.play()

        playbackJob = scope.launch {
            for (chunk in playbackQueue) {
                if (!isActive) break
                if (playbackMuted) continue
                try {
                    track.write(chunk, 0, chunk.size)
                } catch (_: Exception) {
                    break
                }
                if (playbackQueue.isEmpty) {
                    _isPlayingOutput.value = false
                    _outputRms.value = 0f
                }
            }
        }
    }

    private fun requestVoiceAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            previousAudioMode = am.mode
            @Suppress("DEPRECATION")
            previousSpeakerState = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        }
    }

    private fun abandonVoiceAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { am.abandonAudioFocusRequest(it) } }
            focusRequest = null
        }
        runCatching {
            am.mode = previousAudioMode
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = previousSpeakerState
        }
    }

    private fun computeNormalizedRms(pcm: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        var sumSq = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val sample = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toDouble()
            sumSq += sample * sample
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sumSq / samples) / 14000.0
        return rms.toFloat().coerceIn(0f, 1f)
    }
}
