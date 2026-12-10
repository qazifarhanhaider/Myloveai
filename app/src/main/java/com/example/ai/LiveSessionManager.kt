package com.example.ai

import android.util.Log
import com.example.audio.AudioStreamer
import com.example.audio.AudioUtils
import com.example.model.ApiConnectionStatus
import com.example.model.AppState
import com.example.model.MunaSettings
import com.example.tools.MunaToolExecutor
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveServerSetupComplete
import com.google.firebase.ai.type.LiveServerToolCall
import com.google.firebase.ai.type.LiveServerToolCallCancellation
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.LiveSessionResumptionUpdate
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.SessionResumptionConfig
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "LiveSessionManager"

@OptIn(PublicPreviewAPI::class)
class LiveSessionManager(
    private val geminiService: GeminiService,
    private val toolExecutor: MunaToolExecutor,
    private val audioStreamer: AudioStreamer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionMutex = Mutex()

    private var activeSession: LiveSession? = null
    private var receiveJob: Job? = null
    private var reconnectJob: Job? = null
    private var happyResetJob: Job? = null

    private val activeToolJobs = ConcurrentHashMap<String, Job>()

    private var activeSessionHandle: String? = null
    private var currentSettings: MunaSettings = MunaSettings()
    private var shouldStayConnected = false
    private var hasGreetedInCurrentPowerCycle = false
    private var activeModelName = GeminiService.PRIMARY_LIVE_MODEL

    private val _appState = MutableStateFlow(AppState.DISCONNECTED)
    val appState: StateFlow<AppState> = _appState.asStateFlow()

    private val _apiStatus = MutableStateFlow(ApiConnectionStatus.DISCONNECTED)
    val apiStatus: StateFlow<ApiConnectionStatus> = _apiStatus.asStateFlow()

    private val _activeToolLabel = MutableStateFlow<String?>(null)
    val activeToolLabel: StateFlow<String?> = _activeToolLabel.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var onSoundCue: ((AudioUtils.SoundCue) -> Unit)? = null

    fun setSoundCueHandler(handler: ((AudioUtils.SoundCue) -> Unit)?) {
        onSoundCue = handler
    }

    suspend fun startSession(settings: MunaSettings, isResume: Boolean = false) {
        sessionMutex.withLock {
            currentSettings = settings
            shouldStayConnected = true
            _errorMessage.value = null
            reconnectJob?.cancel()
            reconnectJob = null

            if (activeSession != null && !(activeSession?.isClosed() ?: true)) {
                Log.d(TAG, "LiveSession already active; skipping duplicate start.")
                return
            }

            _appState.value = AppState.CONNECTING
            _apiStatus.value = if (isResume) {
                ApiConnectionStatus.RECONNECTING
            } else {
                ApiConnectionStatus.CONNECTING
            }

            try {
                val session = connectWithModelFallback(settings, isResume)
                activeSession = session
                _apiStatus.value = ApiConnectionStatus.CONNECTED

                val audioOk = audioStreamer.startSession(
                    onAudioChunk = { pcm16 ->
                        val current = activeSession
                        if (current != null && !current.isClosed()) {
                            current.sendAudioRealtime(
                                InlineData(pcm16, AudioUtils.INPUT_MIME_TYPE)
                            )
                        }
                    },
                    onBargeInDetected = {
                        if (_appState.value == AppState.SPEAKING) {
                            audioStreamer.flushPlayback()
                            _appState.value = AppState.LISTENING
                        }
                    },
                    onError = { audioErr ->
                        _errorMessage.value = audioErr
                        onSoundCue?.invoke(AudioUtils.SoundCue.ERROR)
                    }
                )

                if (!audioOk) {
                    closeInternal(resetPowerState = true)
                    _errorMessage.value = "Microphone or speaker initialization failed."
                    _apiStatus.value = ApiConnectionStatus.ERROR
                    _appState.value = AppState.DISCONNECTED
                    return
                }

                startReceiveLoop(session)

                if (!isResume && !hasGreetedInCurrentPowerCycle) {
                    hasGreetedInCurrentPowerCycle = true
                    _appState.value = AppState.THINKING
                    triggerGreeting(session)
                } else {
                    _appState.value = AppState.LISTENING
                }

                onSoundCue?.invoke(AudioUtils.SoundCue.ACTIVATE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to establish Gemini Live session", e)
                closeInternal(resetPowerState = false)
                _apiStatus.value = ApiConnectionStatus.ERROR
                _errorMessage.value = formatFriendlyError(e)
                _appState.value = if (shouldStayConnected && settings.autoReconnectEnabled) {
                    AppState.CONNECTING
                } else {
                    AppState.DISCONNECTED
                }
                onSoundCue?.invoke(AudioUtils.SoundCue.ERROR)
                if (shouldStayConnected && settings.autoReconnectEnabled) {
                    scheduleReconnect()
                }
            }
        }
    }

    private suspend fun connectWithModelFallback(
        settings: MunaSettings,
        isResume: Boolean
    ): LiveSession {
        val savedHandle = activeSessionHandle
        val resumption = if (isResume && savedHandle != null) {
            SessionResumptionConfig(handle = savedHandle)
        } else {
            SessionResumptionConfig()
        }

        return try {
            activeModelName = GeminiService.PRIMARY_LIVE_MODEL
            geminiService.createLiveModel(settings, activeModelName).connect(
                sessionResumption = resumption
            )
        } catch (primaryErr: Exception) {
            val msg = primaryErr.message.orEmpty().lowercase()
            val shouldTryFallback = "not found" in msg ||
                "unsupported" in msg ||
                "404" in msg ||
                "model" in msg
            if (!shouldTryFallback) throw primaryErr

            Log.w(
                TAG,
                "Primary live model unavailable; falling back to ${GeminiService.FALLBACK_LIVE_MODEL}",
                primaryErr
            )
            activeModelName = GeminiService.FALLBACK_LIVE_MODEL
            geminiService.createLiveModel(settings, activeModelName).connect(
                sessionResumption = resumption
            )
        }
    }

    private fun triggerGreeting(session: LiveSession) {
        scope.launch {
            try {
                delay(200L)
                if (!session.isClosed()) {
                    session.send(
                        "The user just turned you on. Introduce yourself warmly as Muna in a brief, lively, natural 1-to-2 sentence spoken greeting.",
                        turnComplete = true
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Initial greeting prompt failed", e)
            }
        }
    }

    private fun startReceiveLoop(session: LiveSession) {
        receiveJob?.cancel()
        receiveJob = scope.launch {
            try {
                session.receive().collect { message ->
                    when (message) {
                        is LiveServerSetupComplete -> {
                            Log.d(TAG, "LiveServerSetupComplete received.")
                            if (_appState.value == AppState.CONNECTING) {
                                _appState.value = AppState.LISTENING
                            }
                        }

                        is LiveServerContent -> {
                            handleServerContent(message)
                        }

                        is LiveServerToolCall -> {
                            handleToolCalls(session, message)
                        }

                        is LiveServerToolCallCancellation -> {
                            message.functionIds.forEach { id ->
                                activeToolJobs.remove(id)?.cancel()
                            }
                            _activeToolLabel.value = null
                        }

                        is LiveSessionResumptionUpdate -> {
                            if (message.resumable == true && !message.newHandle.isNullOrBlank()) {
                                activeSessionHandle = message.newHandle
                            }
                        }

                        is LiveServerGoAway -> {
                            Log.w(TAG, "LiveServerGoAway received (${message.timeLeft}); scheduling seamless resume.")
                            if (shouldStayConnected) {
                                scheduleReconnect(delayMs = 250L, resumeWithHandle = true)
                            }
                        }
                    }
                }

                // Stream ended normally or unexpectedly
                if (shouldStayConnected) {
                    Log.w(TAG, "Live session stream ended while powered on.")
                    handleUnexpectedDisconnect("Connection closed.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error in LiveSession receive loop", e)
                if (shouldStayConnected) {
                    handleUnexpectedDisconnect(formatFriendlyError(e))
                }
            }
        }
    }

    private fun handleServerContent(contentMsg: LiveServerContent) {
        if (contentMsg.interrupted) {
            Log.d(TAG, "Server signaled interruption; flushing AudioTrack.")
            audioStreamer.flushPlayback()
            _appState.value = AppState.LISTENING
            return
        }

        val parts = contentMsg.content?.parts.orEmpty()
        var receivedAudio = false
        for (part in parts) {
            if (part is InlineDataPart && part.mimeType.startsWith("audio/pcm")) {
                receivedAudio = true
                _appState.value = AppState.SPEAKING
                audioStreamer.enqueueOutputAudio(part.inlineData)
            }
        }

        if (contentMsg.turnComplete) {
            scope.launch {
                // Allow brief audio drain if audio was just queued, unless interrupted
                if (receivedAudio || audioStreamer.isPlayingAudio.value) {
                    var waited = 0
                    while (audioStreamer.isPlayingAudio.value && waited < 40) {
                        delay(80L)
                        waited++
                    }
                }
                if (shouldStayConnected && _appState.value == AppState.SPEAKING) {
                    _appState.value = AppState.LISTENING
                }
            }
        }
    }

    private fun handleToolCalls(session: LiveSession, toolCall: LiveServerToolCall) {
        _appState.value = AppState.THINKING
        onSoundCue?.invoke(AudioUtils.SoundCue.TOOL_TRIGGER)

        val calls = toolCall.functionCalls
        val callKey = calls.firstOrNull()?.id ?: calls.firstOrNull()?.name ?: "batch"
        val job = scope.launch {
            try {
                val responses = mutableListOf<FunctionResponsePart>()
                var anySuccess = false
                for (call in calls) {
                    _activeToolLabel.value = humanToolLabel(call.name)
                    val responsePart = toolExecutor.execute(call)
                    if (responsePart.response["success"]?.toString() == "true") {
                        anySuccess = true
                    }
                    responses.add(responsePart)
                }
                _activeToolLabel.value = null
                if (!session.isClosed()) {
                    session.sendFunctionResponse(responses)
                }
                if (anySuccess) {
                    pulseHappyState()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed handling tool calls", e)
                _activeToolLabel.value = null
            } finally {
                activeToolJobs.remove(callKey)
            }
        }
        activeToolJobs[callKey] = job
    }

    private fun pulseHappyState() {
        happyResetJob?.cancel()
        happyResetJob = scope.launch {
            if (_appState.value == AppState.THINKING || _appState.value == AppState.LISTENING) {
                _appState.value = AppState.HAPPY
                delay(1400L)
                if (_appState.value == AppState.HAPPY && shouldStayConnected) {
                    _appState.value = AppState.LISTENING
                }
            }
        }
    }

    private fun handleUnexpectedDisconnect(reason: String) {
        _apiStatus.value = ApiConnectionStatus.ERROR
        _errorMessage.value = reason
        if (currentSettings.autoReconnectEnabled && shouldStayConnected) {
            scheduleReconnect(delayMs = 2_000L, resumeWithHandle = activeSessionHandle != null)
        } else {
            scope.launch {
                stopSession(resetGreetingFlag = false)
            }
        }
    }

    private fun scheduleReconnect(delayMs: Long = 2_500L, resumeWithHandle: Boolean = true) {
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            _apiStatus.value = ApiConnectionStatus.RECONNECTING
            _appState.value = AppState.CONNECTING
            delay(delayMs)
            if (shouldStayConnected) {
                closeInternal(resetPowerState = false)
                startSession(currentSettings, isResume = resumeWithHandle)
            }
        }
    }

    suspend fun stopSession(resetGreetingFlag: Boolean = true) {
        sessionMutex.withLock {
            shouldStayConnected = false
            reconnectJob?.cancel()
            reconnectJob = null
            if (resetGreetingFlag) {
                hasGreetedInCurrentPowerCycle = false
                activeSessionHandle = null
            }
            closeInternal(resetPowerState = true)
            _apiStatus.value = ApiConnectionStatus.DISCONNECTED
            _appState.value = AppState.DISCONNECTED
            _activeToolLabel.value = null
            onSoundCue?.invoke(AudioUtils.SoundCue.DEACTIVATE)
        }
    }

    fun setMuted(muted: Boolean) {
        audioStreamer.setMuted(muted)
        if (shouldStayConnected && _apiStatus.value == ApiConnectionStatus.CONNECTED) {
            _appState.value = if (muted) AppState.IDLE else AppState.LISTENING
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    private suspend fun closeInternal(resetPowerState: Boolean) {
        receiveJob?.cancel()
        receiveJob = null
        happyResetJob?.cancel()
        happyResetJob = null
        activeToolJobs.values.forEach { it.cancel() }
        activeToolJobs.clear()

        audioStreamer.stopSession()

        try {
            activeSession?.stopReceiving()
        } catch (_: Exception) {
        }
        try {
            activeSession?.close()
        } catch (_: Exception) {
        }
        activeSession = null

        if (resetPowerState) {
            _activeToolLabel.value = null
        }
    }

    private fun humanToolLabel(name: String): String = when (name) {
        "openWebsite" -> "Opening website"
        "getCurrentTime" -> "Checking time"
        "getDeviceInformation" -> "Checking device status"
        "searchInformation" -> "Searching knowledge"
        "calculate" -> "Calculating"
        "controlMedia" -> "Controlling media"
        else -> "Running tool"
    }

    private fun formatFriendlyError(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            "403" in msg || "app check" in msg.lowercase() ->
                "App Check attestation failed (HTTP 403). Please verify Firebase setup."
            "network" in msg.lowercase() || "unresolved" in msg.lowercase() || "socket" in msg.lowercase() ->
                "Network connection interrupted. Check your internet connection."
            "quota" in msg.lowercase() || "429" in msg ->
                "Live API rate limit reached. Please wait a moment and try again."
            msg.isNotBlank() -> msg
            else -> "Unable to connect to Muna Live voice service."
        }
    }

    fun release() {
        scope.launch {
            stopSession(resetGreetingFlag = true)
            scope.cancel()
        }
        audioStreamer.release()
    }
}
