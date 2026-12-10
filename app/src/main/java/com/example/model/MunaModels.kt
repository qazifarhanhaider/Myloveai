package com.example.model

enum class AppState {
    DISCONNECTED,
    IDLE,
    CONNECTING,
    LISTENING,
    THINKING,
    SPEAKING,
    HAPPY
}

enum class LanguagePreference(
    val displayName: String,
    val nativeLabel: String,
    val promptHint: String
) {
    AUTO(
        displayName = "Auto Detect",
        nativeLabel = "English • हिन्दी • नेपाली",
        promptHint = "Automatically detect whether the user is speaking English, Hindi, or Nepali and reply naturally in that exact language."
    ),
    ENGLISH(
        displayName = "English",
        nativeLabel = "English (Primary)",
        promptHint = "Respond primarily in natural conversational English unless the user explicitly switches to Hindi or Nepali."
    ),
    HINDI(
        displayName = "Hindi",
        nativeLabel = "हिन्दी (Hindi)",
        promptHint = "Respond primarily in natural conversational Hindi (with warm Hinglish phrasing if natural) unless the user asks for another language."
    ),
    NEPALI(
        displayName = "Nepali",
        nativeLabel = "नेपाली (Nepali)",
        promptHint = "Respond primarily in natural conversational Nepali unless the user explicitly switches to English or Hindi."
    )
}

enum class MunaVoiceOption(
    val voiceId: String,
    val displayName: String,
    val tagline: String
) {
    AOEDE("Aoede", "Aoede", "Breezy & expressive"),
    LEDA("Leda", "Leda", "Youthful & lively"),
    ZEPHYR("Zephyr", "Zephyr", "Bright & energetic"),
    KORE("Kore", "Kore", "Confident & poised"),
    SULAFAT("Sulafat", "Sulafat", "Warm & supportive"),
    DESPINA("Despina", "Despina", "Smooth & natural"),
    AUTONOE("Autonoe", "Autonoe", "Crisp & witty"),
    ACHERNAR("Achernar", "Achernar", "Soft & gentle")
}

data class AvatarAssetConfig(
    val customDefaultUri: String? = null,
    val customHappyUri: String? = null
)

data class DashboardMediaConfig(
    val customLogoUri: String? = null,
    val customVideoUri: String? = null,
    val isVideoCleared: Boolean = false
)

data class MunaSettings(
    val assistantName: String = "Muna",
    val voice: MunaVoiceOption = MunaVoiceOption.AOEDE,
    val language: LanguagePreference = LanguagePreference.AUTO,
    val soundEffectsEnabled: Boolean = true,
    val autoReconnectEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    val avatarAssets: AvatarAssetConfig = AvatarAssetConfig(),
    val dashboardMedia: DashboardMediaConfig = DashboardMediaConfig()
)

enum class ApiConnectionStatus(val label: String) {
    DISCONNECTED("Standby"),
    CONNECTING("Handshaking"),
    CONNECTED("Live Stream Active"),
    RECONNECTING("Reconnecting"),
    ERROR("Attention Needed")
}

enum class CloudSyncStatus {
    SYNCING,
    SYNCED,
    OFFLINE,
    ERROR
}

data class MunaUiState(
    val appState: AppState = AppState.DISCONNECTED,
    val isPoweredOn: Boolean = false,
    val isMicMuted: Boolean = false,
    val hasMicPermission: Boolean = false,
    val isOnline: Boolean = true,
    val apiStatus: ApiConnectionStatus = ApiConnectionStatus.DISCONNECTED,
    val inputAmplitude: Float = 0f,
    val outputAmplitude: Float = 0f,
    val activeToolLabel: String? = null,
    val statusNotice: String? = null,
    val errorMessage: String? = null,
    val showPermissionRationale: Boolean = false,
    val settings: MunaSettings = MunaSettings(),
    val userDisplayName: String = "",
    val userEmail: String = "",
    val totalVoiceSessions: Long = 0L,
    val cloudSyncStatus: CloudSyncStatus = CloudSyncStatus.SYNCING
)
