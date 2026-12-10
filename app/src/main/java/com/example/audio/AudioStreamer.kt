package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "AudioStreamer"

/**
 * Manages full-duplex low-latency PCM16 audio capture (16 kHz) and playback (24 kHz),
 * hardware echo cancellation, audio focus, and immediate barge-in playback flushing.
 */
class AudioStreamer(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var audioTrack: AudioTrack? = null

    private var captureJob: Job? = null
    private var playbackJob: Job? = null

    private val isCapturing = AtomicBoolean(false)
    private val isMuted = AtomicBoolean(false)
    private val isPlaybackFlushing = AtomicBoolean(false)
    private val playbackQueue = Channel<ByteArray>(capacity = Channel.UNLIMITED)

    private var focusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var previousAudioMode: Int? = null

    private val _inputAmplitude = MutableStateFlow(0f)
    val inputAmplitude: StateFlow<Float> = _inputAmplitude.asStateFlow()

    private val _outputAmplitude = MutableStateFlow(0f)
    val outputAmplitude: StateFlow<Float> = _outputAmplitude.asStateFlow()

    private val _isPlayingAudio = MutableStateFlow(false)
    val isPlayingAudio: StateFlow<Boolean> = _isPlayingAudio.asStateFlow()

    private var onFocusLostCallback: (() -> Unit)? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.w(TAG, "Audio focus lost ($focusChange); pausing playback.")
                flushPlayback()
                onFocusLostCallback?.invoke()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                audioTrack?.setVolume(0.25f)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                audioTrack?.setVolume(1.0f)
            }
        }
    }

    fun setOnFocusLostListener(listener: (() -> Unit)?) {
        onFocusLostCallback = listener
    }

    fun setMuted(muted: Boolean) {
        isMuted.set(muted)
        if (muted) {
            _inputAmplitude.value = 0f
        }
    }

    @SuppressLint("MissingPermission")
    fun startSession(
        onAudioChunk: suspend (ByteArray) -> Unit,
        onBargeInDetected: () -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        stopSession()

        requestAudioFocus()
        configureAudioRoutingForVoice()

        val trackStarted = initAudioTrack()
        if (!trackStarted) {
            onError("Unable to initialize audio playback hardware.")
            stopSession()
            return false
        }

        val recordStarted = initAudioRecord()
        if (!recordStarted) {
            onError("Unable to initialize microphone capture.")
            stopSession()
            return false
        }

        startPlaybackLoop()
        startCaptureLoop(onAudioChunk, onBargeInDetected, onError)
        return true
    }

    private fun initAudioRecord(): Boolean {
        val minBufSize = AudioRecord.getMinBufferSize(
            AudioUtils.INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufSize <= 0) {
            Log.e(TAG, "Invalid AudioRecord buffer size: $minBufSize")
            return false
        }

        // 100ms chunks = 3200 bytes at 16kHz 16-bit mono
        val bufferSize = (minBufSize * 2).coerceAtLeast(6400)
        return try {
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                AudioUtils.INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                return false
            }

            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }

            record.startRecording()
            audioRecord = record
            isCapturing.set(true)
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "RECORD_AUDIO permission missing", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize AudioRecord", e)
            false
        }
    }

    private fun initAudioTrack(): Boolean {
        val minBufSize = AudioTrack.getMinBufferSize(
            AudioUtils.OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufSize <= 0) {
            Log.e(TAG, "Invalid AudioTrack buffer size: $minBufSize")
            return false
        }

        val bufferSize = (minBufSize * 2).coerceAtLeast(9600)
        return try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(AudioUtils.OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return false
            }
            track.play()
            audioTrack = track
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize AudioTrack", e)
            false
        }
    }

    private fun startCaptureLoop(
        onAudioChunk: suspend (ByteArray) -> Unit,
        onBargeInDetected: () -> Unit,
        onError: (String) -> Unit
    ) {
        captureJob = scope.launch {
            // 640 bytes = 20ms at 16kHz PCM16; batch ~80ms (2560 bytes) for smooth streaming
            val chunkBuffer = ByteArray(2560)
            var highEnergyFrames = 0

            while (currentCoroutineContext().isActive && isCapturing.get()) {
                val record = audioRecord ?: break
                val bytesRead = try {
                    record.read(chunkBuffer, 0, chunkBuffer.size)
                } catch (e: Exception) {
                    Log.e(TAG, "AudioRecord read error", e)
                    onError("Microphone stream interrupted.")
                    break
                }

                if (bytesRead > 0) {
                    if (isMuted.get()) {
                        _inputAmplitude.value = 0f
                        continue
                    }

                    val payload = chunkBuffer.copyOf(bytesRead)
                    val amp = AudioUtils.calculateNormalizedRms(payload, bytesRead)
                    _inputAmplitude.value = amp

                    // Local barge-in safeguard: if user speaks clearly while assistant is speaking
                    if (_isPlayingAudio.value && amp > 0.28f) {
                        highEnergyFrames++
                        if (highEnergyFrames >= 2) {
                            highEnergyFrames = 0
                            onBargeInDetected()
                        }
                    } else {
                        highEnergyFrames = 0
                    }

                    try {
                        onAudioChunk(payload)
                    } catch (e: Exception) {
                        Log.w(TAG, "Audio chunk send failed: ${e.message}")
                    }
                } else if (bytesRead < 0) {
                    Log.w(TAG, "AudioRecord returned error code: $bytesRead")
                }
            }
            _inputAmplitude.value = 0f
        }
    }

    private fun startPlaybackLoop() {
        playbackJob = scope.launch {
            while (currentCoroutineContext().isActive) {
                val chunk = playbackQueue.receive()
                if (isPlaybackFlushing.get() || chunk.isEmpty()) {
                    continue
                }
                val track = audioTrack ?: continue
                try {
                    _isPlayingAudio.value = true
                    _outputAmplitude.value = AudioUtils.calculateNormalizedRms(chunk)
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                        track.play()
                    }
                    var offset = 0
                    while (offset < chunk.size && !isPlaybackFlushing.get() && currentCoroutineContext().isActive) {
                        val written = track.write(chunk, offset, chunk.size - offset)
                        if (written <= 0) break
                        offset += written
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "AudioTrack write failed", e)
                } finally {
                    if (playbackQueue.isEmpty) {
                        _outputAmplitude.value = 0f
                        _isPlayingAudio.value = false
                    }
                }
            }
        }
    }

    fun enqueueOutputAudio(pcm24kHz: ByteArray) {
        if (pcm24kHz.isEmpty()) return
        isPlaybackFlushing.set(false)
        playbackQueue.trySend(pcm24kHz)
    }

    /**
     * Immediately halts queued and active assistant audio output on barge-in / interruption.
     */
    fun flushPlayback() {
        isPlaybackFlushing.set(true)
        while (playbackQueue.tryReceive().isSuccess) {
            // Drain all pending chunks
        }
        try {
            audioTrack?.let { track ->
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.pause()
                    track.flush()
                    track.play()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error flushing AudioTrack", e)
        }
        _outputAmplitude.value = 0f
        _isPlayingAudio.value = false
        isPlaybackFlushing.set(false)
    }

    private fun configureAudioRoutingForVoice() {
        try {
            if (previousAudioMode == null) {
                previousAudioMode = audioManager.mode
            }
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            // Route to speakerphone unless wired/Bluetooth headset is active
            val hasExternalOutput = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
                    device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        device.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isWiredHeadsetOn || audioManager.isBluetoothA2dpOn
            }
            if (!hasExternalOutput) {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing configuration warning", e)
        }
    }

    private fun restoreAudioRouting() {
        try {
            previousAudioMode?.let { audioManager.mode = it }
            previousAudioMode = null
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
        } catch (_: Exception) {
        }
    }

    private fun requestAudioFocus() {
        if (hasAudioFocus) return
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        if (!hasAudioFocus) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
        }
        hasAudioFocus = false
    }

    fun stopSession() {
        isCapturing.set(false)
        captureJob?.cancel()
        captureJob = null
        playbackJob?.cancel()
        playbackJob = null

        flushPlayback()

        try {
            echoCanceler?.release()
        } catch (_: Exception) {
        }
        echoCanceler = null

        try {
            noiseSuppressor?.release()
        } catch (_: Exception) {
        }
        noiseSuppressor = null

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        try {
            audioTrack?.stop()
        } catch (_: Exception) {
        }
        try {
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null

        restoreAudioRouting()
        abandonAudioFocus()

        _inputAmplitude.value = 0f
        _outputAmplitude.value = 0f
        _isPlayingAudio.value = false
    }

    fun release() {
        stopSession()
        scope.cancel()
    }
}
