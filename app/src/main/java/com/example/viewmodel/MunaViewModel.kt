package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.GeminiService
import com.example.ai.LiveSessionManager
import com.example.audio.AudioStreamer
import com.example.audio.AudioUtils
import com.example.data.CloudSyncRepository
import com.example.data.SettingsRepository
import com.example.model.ApiConnectionStatus
import com.example.model.AppState
import com.example.model.CloudSyncStatus
import com.example.model.LanguagePreference
import com.example.model.MunaSettings
import com.example.model.MunaUiState
import com.example.model.MunaVoiceOption
import com.example.tools.MunaToolExecutor
import com.example.utils.ConnectivityObserver
import com.example.utils.PermissionsHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "MunaViewModel"

class MunaViewModel(
    application: Application,
    private val cloudSyncRepository: CloudSyncRepository,
    private val currentUser: FirebaseUser
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val connectivityObserver = ConnectivityObserver(appContext)
    private val audioStreamer = AudioStreamer(appContext)
    private val toolExecutor = MunaToolExecutor(appContext, connectivityObserver)
    private val geminiService = GeminiService(toolExecutor)
    private val liveSessionManager = LiveSessionManager(geminiService, toolExecutor, audioStreamer)

    private val _uiState = MutableStateFlow(
        MunaUiState(
            hasMicPermission = PermissionsHelper.hasRecordAudioPermission(appContext),
            isOnline = connectivityObserver.isCurrentlyOnline(),
            userDisplayName = currentUser.displayName.orEmpty(),
            userEmail = currentUser.email.orEmpty(),
            cloudSyncStatus = if (connectivityObserver.isCurrentlyOnline()) {
                CloudSyncStatus.SYNCING
            } else {
                CloudSyncStatus.OFFLINE
            }
        )
    )
    val uiState: StateFlow<MunaUiState> = _uiState.asStateFlow()

    private var wasActiveBeforeBackground = false
    private var hasSeededCloudPrefs = false

    init {
        audioStreamer.setOnFocusLostListener {
            if (_uiState.value.isPoweredOn && !_uiState.value.isMicMuted) {
                setMicMuted(true)
                _uiState.update {
                    it.copy(statusNotice = "Microphone muted while another app uses audio.")
                }
            }
        }

        liveSessionManager.setSoundCueHandler { cue ->
            if (_uiState.value.settings.soundEffectsEnabled) {
                viewModelScope.launch {
                    AudioUtils.playCue(cue)
                }
            }
        }

        viewModelScope.launch {
            combine(
                settingsRepository.settingsFlow,
                connectivityObserver.isOnlineFlow,
                liveSessionManager.appState,
                liveSessionManager.apiStatus,
                liveSessionManager.activeToolLabel
            ) { settings, online, appState, apiStatus, toolLabel ->
                Tuple5(settings, online, appState, apiStatus, toolLabel)
            }.collect { (settings, online, appState, apiStatus, toolLabel) ->
                _uiState.update { current ->
                    val statusNotice = when {
                        !online -> "No internet connection. Waiting to reconnect…"
                        current.statusNotice?.startsWith("No internet") == true -> null
                        else -> current.statusNotice
                    }
                    val syncStatus = if (!online) {
                        CloudSyncStatus.OFFLINE
                    } else if (current.cloudSyncStatus == CloudSyncStatus.OFFLINE) {
                        CloudSyncStatus.SYNCED
                    } else {
                        current.cloudSyncStatus
                    }
                    current.copy(
                        settings = settings,
                        isOnline = online,
                        appState = if (current.isPoweredOn) appState else AppState.DISCONNECTED,
                        apiStatus = apiStatus,
                        activeToolLabel = toolLabel,
                        statusNotice = statusNotice,
                        cloudSyncStatus = syncStatus
                    )
                }
            }
        }

        viewModelScope.launch {
            liveSessionManager.errorMessage.collect { err ->
                _uiState.update { it.copy(errorMessage = err) }
            }
        }

        viewModelScope.launch {
            audioStreamer.inputAmplitude.collect { amp ->
                _uiState.update { it.copy(inputAmplitude = amp) }
            }
        }

        viewModelScope.launch {
            audioStreamer.outputAmplitude.collect { amp ->
                _uiState.update { it.copy(outputAmplitude = amp) }
            }
        }

        initializeCloudSync()
    }

    private fun initializeCloudSync() {
        viewModelScope.launch {
            val profileResult = cloudSyncRepository.ensureUserProfile(currentUser)
            if (profileResult.isFailure) {
                _uiState.update {
                    it.copy(
                        cloudSyncStatus = if (it.isOnline) CloudSyncStatus.ERROR else CloudSyncStatus.OFFLINE
                    )
                }
            }
        }

        viewModelScope.launch {
            cloudSyncRepository.observeUserProfile(currentUser.uid).collect { result ->
                result.fold(
                    onSuccess = { profile ->
                        _uiState.update { current ->
                            current.copy(
                                userDisplayName = profile?.displayName?.ifBlank { currentUser.displayName.orEmpty() }
                                    ?: currentUser.displayName.orEmpty(),
                                userEmail = profile?.email?.ifBlank { currentUser.email.orEmpty() }
                                    ?: currentUser.email.orEmpty(),
                                totalVoiceSessions = profile?.totalVoiceSessions ?: current.totalVoiceSessions,
                                cloudSyncStatus = if (current.isOnline) CloudSyncStatus.SYNCED else CloudSyncStatus.OFFLINE
                            )
                        }
                    },
                    onFailure = {
                        _uiState.update { current ->
                            current.copy(
                                cloudSyncStatus = if (current.isOnline) CloudSyncStatus.ERROR else CloudSyncStatus.OFFLINE
                            )
                        }
                    }
                )
            }
        }

        viewModelScope.launch {
            cloudSyncRepository.observePreferences(currentUser.uid).collect { result ->
                result.fold(
                    onSuccess = { cloudPrefs ->
                        if (cloudPrefs == null) {
                            if (!hasSeededCloudPrefs) {
                                hasSeededCloudPrefs = true
                                val localSettings = settingsRepository.settingsFlow.first()
                                syncPreferencesToCloud(localSettings)
                            }
                        } else {
                            hasSeededCloudPrefs = true
                            val currentLocal = settingsRepository.settingsFlow.first()
                            val needsLocalUpdate =
                                currentLocal.voice.voiceId != cloudPrefs.voiceId ||
                                    currentLocal.language.name != cloudPrefs.languageCode ||
                                    currentLocal.soundEffectsEnabled != cloudPrefs.soundEffectsEnabled ||
                                    currentLocal.autoReconnectEnabled != cloudPrefs.autoReconnectEnabled ||
                                    currentLocal.animationsEnabled != cloudPrefs.animationsEnabled

                            if (needsLocalUpdate) {
                                settingsRepository.applyCloudPreferences(
                                    voiceId = cloudPrefs.voiceId,
                                    languageCode = cloudPrefs.languageCode,
                                    soundEffectsEnabled = cloudPrefs.soundEffectsEnabled,
                                    autoReconnectEnabled = cloudPrefs.autoReconnectEnabled,
                                    animationsEnabled = cloudPrefs.animationsEnabled
                                )
                            }
                            _uiState.update { current ->
                                current.copy(
                                    cloudSyncStatus = if (current.isOnline) CloudSyncStatus.SYNCED else CloudSyncStatus.OFFLINE
                                )
                            }
                        }
                    },
                    onFailure = {
                        _uiState.update { current ->
                            current.copy(
                                cloudSyncStatus = if (current.isOnline) CloudSyncStatus.ERROR else CloudSyncStatus.OFFLINE
                            )
                        }
                    }
                )
            }
        }
    }

    private fun syncPreferencesToCloud(updatedSettings: MunaSettings) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    cloudSyncStatus = if (it.isOnline) CloudSyncStatus.SYNCING else CloudSyncStatus.OFFLINE
                )
            }
            val result = cloudSyncRepository.savePreferences(updatedSettings)
            _uiState.update { current ->
                current.copy(
                    cloudSyncStatus = when {
                        !current.isOnline -> CloudSyncStatus.OFFLINE
                        result.isSuccess -> CloudSyncStatus.SYNCED
                        else -> CloudSyncStatus.ERROR
                    }
                )
            }
        }
    }

    fun refreshMicPermission() {
        val granted = PermissionsHelper.hasRecordAudioPermission(appContext)
        _uiState.update {
            it.copy(
                hasMicPermission = granted,
                showPermissionRationale = if (granted) false else it.showPermissionRationale
            )
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasMicPermission = granted,
                showPermissionRationale = !granted,
                errorMessage = if (granted) null else "Microphone permission is required for Muna to hear you."
            )
        }
        if (granted && !_uiState.value.isPoweredOn) {
            powerOn()
        }
    }

    fun dismissPermissionRationale() {
        _uiState.update { it.copy(showPermissionRationale = false) }
    }

    fun clearError() {
        liveSessionManager.clearError()
        _uiState.update { it.copy(errorMessage = null, statusNotice = null) }
    }

    fun togglePower() {
        if (_uiState.value.isPoweredOn) {
            powerOff()
        } else {
            powerOn()
        }
    }

    fun onMicrophoneButtonTapped(requestPermission: () -> Unit) {
        val state = _uiState.value
        if (!state.hasMicPermission) {
            requestPermission()
            return
        }
        if (!state.isPoweredOn) {
            powerOn()
        } else {
            setMicMuted(!state.isMicMuted)
        }
    }

    fun powerOn() {
        val state = _uiState.value
        if (!PermissionsHelper.hasRecordAudioPermission(appContext)) {
            _uiState.update {
                it.copy(
                    hasMicPermission = false,
                    showPermissionRationale = true
                )
            }
            return
        }
        if (!connectivityObserver.isCurrentlyOnline()) {
            _uiState.update {
                it.copy(
                    isOnline = false,
                    errorMessage = "You appear to be offline. Connect to the internet to talk with Muna."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isPoweredOn = true,
                isMicMuted = false,
                errorMessage = null,
                statusNotice = null
            )
        }
        liveSessionManager.setMuted(false)
        viewModelScope.launch {
            liveSessionManager.startSession(state.settings)
        }
        viewModelScope.launch {
            cloudSyncRepository.incrementVoiceSessionCount()
        }
    }

    fun powerOff() {
        _uiState.update {
            it.copy(
                isPoweredOn = false,
                isMicMuted = false,
                appState = AppState.DISCONNECTED,
                apiStatus = ApiConnectionStatus.DISCONNECTED,
                activeToolLabel = null,
                statusNotice = null
            )
        }
        viewModelScope.launch {
            liveSessionManager.stopSession(resetGreetingFlag = true)
        }
    }

    suspend fun prepareForSignOut() {
        _uiState.update {
            it.copy(
                isPoweredOn = false,
                isMicMuted = false,
                appState = AppState.DISCONNECTED,
                apiStatus = ApiConnectionStatus.DISCONNECTED,
                activeToolLabel = null,
                statusNotice = null
            )
        }
        liveSessionManager.stopSession(resetGreetingFlag = true)
    }

    fun setMicMuted(muted: Boolean) {
        _uiState.update { it.copy(isMicMuted = muted) }
        liveSessionManager.setMuted(muted)
    }

    fun updateVoice(voice: MunaVoiceOption) {
        val updated = _uiState.value.settings.copy(voice = voice)
        viewModelScope.launch {
            settingsRepository.setVoice(voice)
            syncPreferencesToCloud(updated)
            restartSessionIfActive(updated)
        }
    }

    fun updateLanguage(language: LanguagePreference) {
        val updated = _uiState.value.settings.copy(language = language)
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            syncPreferencesToCloud(updated)
            restartSessionIfActive(updated)
        }
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(soundEffectsEnabled = enabled)
        viewModelScope.launch {
            settingsRepository.setSoundEffectsEnabled(enabled)
            syncPreferencesToCloud(updated)
        }
    }

    fun setAutoReconnectEnabled(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(autoReconnectEnabled = enabled)
        viewModelScope.launch {
            settingsRepository.setAutoReconnectEnabled(enabled)
            syncPreferencesToCloud(updated)
        }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(animationsEnabled = enabled)
        viewModelScope.launch {
            settingsRepository.setAnimationsEnabled(enabled)
            syncPreferencesToCloud(updated)
        }
    }

    fun updateCustomDefaultAvatar(sourceUri: Uri) {
        viewModelScope.launch {
            val savedPath = copyImageToInternalStorage(sourceUri, "muna_avatar_default_custom.jpg")
            if (savedPath != null) {
                settingsRepository.setCustomDefaultAvatarUri(savedPath)
            }
        }
    }

    fun updateCustomHappyAvatar(sourceUri: Uri) {
        viewModelScope.launch {
            val savedPath = copyImageToInternalStorage(sourceUri, "muna_avatar_happy_custom.jpg")
            if (savedPath != null) {
                settingsRepository.setCustomHappyAvatarUri(savedPath)
            }
        }
    }

    fun resetAvatars() {
        viewModelScope.launch {
            settingsRepository.resetAvatarAssets()
            withContext(Dispatchers.IO) {
                File(appContext.filesDir, "muna_avatar_default_custom.jpg").delete()
                File(appContext.filesDir, "muna_avatar_happy_custom.jpg").delete()
            }
        }
    }

    fun updateDashboardLogo(sourceUri: Uri) {
        viewModelScope.launch {
            val savedPath = copyMediaToInternalStorage(
                uri = sourceUri,
                prefix = "muna_brand_logo_custom_",
                extension = "jpg",
                appendCacheBust = true
            )
            if (savedPath != null) {
                settingsRepository.setDashboardLogoUri(savedPath)
            } else {
                _uiState.update { it.copy(errorMessage = "Could not load selected logo image.") }
            }
        }
    }

    fun updateDashboardVideo(sourceUri: Uri) {
        viewModelScope.launch {
            val savedPath = copyMediaToInternalStorage(
                uri = sourceUri,
                prefix = "muna_showcase_video_custom_",
                extension = "mp4",
                appendCacheBust = false
            )
            if (savedPath != null) {
                settingsRepository.setDashboardVideoUri(savedPath)
            } else {
                _uiState.update { it.copy(errorMessage = "Could not load selected video file.") }
            }
        }
    }

    fun clearDashboardVideo() {
        viewModelScope.launch {
            settingsRepository.setDashboardVideoCleared(true)
            withContext(Dispatchers.IO) {
                appContext.filesDir.listFiles { _, name ->
                    name.startsWith("muna_showcase_video_custom_")
                }?.forEach { it.delete() }
            }
        }
    }

    fun restoreDefaultDashboardMedia() {
        viewModelScope.launch {
            settingsRepository.resetDashboardMedia()
            withContext(Dispatchers.IO) {
                appContext.filesDir.listFiles { _, name ->
                    name.startsWith("muna_showcase_video_custom_") ||
                        name.startsWith("muna_brand_logo_custom_")
                }?.forEach { it.delete() }
            }
        }
    }

    private suspend fun copyMediaToInternalStorage(
        uri: Uri,
        prefix: String,
        extension: String,
        appendCacheBust: Boolean
    ): String? {
        return withContext(Dispatchers.IO) {
            try {
                appContext.filesDir.listFiles { _, name -> name.startsWith(prefix) }
                    ?.forEach { it.delete() }
                val outFile = File(appContext.filesDir, "$prefix${System.currentTimeMillis()}.$extension")
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                val rawUri = Uri.fromFile(outFile).toString()
                if (appendCacheBust) "$rawUri?v=${System.currentTimeMillis()}" else rawUri
            } catch (e: Exception) {
                Log.e(TAG, "Failed copying custom media asset", e)
                null
            }
        }
    }

    private suspend fun copyImageToInternalStorage(uri: Uri, targetFileName: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val outFile = File(appContext.filesDir, targetFileName)
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                Uri.fromFile(outFile).toString() + "?v=${System.currentTimeMillis()}"
            } catch (e: Exception) {
                Log.e(TAG, "Failed copying custom avatar image", e)
                null
            }
        }
    }

    private fun restartSessionIfActive(updatedSettings: MunaSettings = _uiState.value.settings) {
        if (_uiState.value.isPoweredOn) {
            viewModelScope.launch {
                liveSessionManager.stopSession(resetGreetingFlag = false)
                liveSessionManager.startSession(updatedSettings, isResume = false)
            }
        }
    }

    fun onAppPaused() {
        if (_uiState.value.isPoweredOn) {
            wasActiveBeforeBackground = true
            setMicMuted(true)
        }
    }

    fun onAppResumed() {
        refreshMicPermission()
        if (wasActiveBeforeBackground && _uiState.value.isPoweredOn) {
            wasActiveBeforeBackground = false
            setMicMuted(false)
        }
    }

    override fun onCleared() {
        super.onCleared()
        liveSessionManager.release()
    }

    companion object {
        fun factory(
            application: Application,
            firestore: FirebaseFirestore,
            auth: FirebaseAuth,
            user: FirebaseUser
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MunaViewModel(
                    application = application,
                    cloudSyncRepository = CloudSyncRepository(firestore, auth),
                    currentUser = user
                )
            }
        }
    }
}

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)
