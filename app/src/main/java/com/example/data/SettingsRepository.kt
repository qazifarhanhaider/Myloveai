package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AvatarAssetConfig
import com.example.model.DashboardMediaConfig
import com.example.model.LanguagePreference
import com.example.model.MunaSettings
import com.example.model.MunaVoiceOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.munaDataStore: DataStore<Preferences> by preferencesDataStore(name = "muna_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val VOICE_ID = stringPreferencesKey("voice_id")
        val LANGUAGE = stringPreferencesKey("language_pref")
        val SOUND_EFFECTS = booleanPreferencesKey("sound_effects_enabled")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect_enabled")
        val ANIMATIONS = booleanPreferencesKey("animations_enabled")
        val CUSTOM_DEFAULT_AVATAR = stringPreferencesKey("custom_default_avatar_uri")
        val CUSTOM_HAPPY_AVATAR = stringPreferencesKey("custom_happy_avatar_uri")
        val DASHBOARD_LOGO_URI = stringPreferencesKey("dashboard_logo_uri")
        val DASHBOARD_VIDEO_URI = stringPreferencesKey("dashboard_video_uri")
        val DASHBOARD_VIDEO_CLEARED = booleanPreferencesKey("dashboard_video_cleared")
    }

    val settingsFlow: Flow<MunaSettings> = context.munaDataStore.data.map { prefs ->
        val voice = MunaVoiceOption.entries.firstOrNull {
            it.voiceId == prefs[Keys.VOICE_ID]
        } ?: MunaVoiceOption.AOEDE

        val language = LanguagePreference.entries.firstOrNull {
            it.name == prefs[Keys.LANGUAGE]
        } ?: LanguagePreference.AUTO

        MunaSettings(
            assistantName = "Muna",
            voice = voice,
            language = language,
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS] ?: true,
            autoReconnectEnabled = prefs[Keys.AUTO_RECONNECT] ?: true,
            animationsEnabled = prefs[Keys.ANIMATIONS] ?: true,
            avatarAssets = AvatarAssetConfig(
                customDefaultUri = prefs[Keys.CUSTOM_DEFAULT_AVATAR],
                customHappyUri = prefs[Keys.CUSTOM_HAPPY_AVATAR]
            ),
            dashboardMedia = DashboardMediaConfig(
                customLogoUri = prefs[Keys.DASHBOARD_LOGO_URI],
                customVideoUri = prefs[Keys.DASHBOARD_VIDEO_URI],
                isVideoCleared = prefs[Keys.DASHBOARD_VIDEO_CLEARED] ?: false
            )
        )
    }

    suspend fun setVoice(voice: MunaVoiceOption) {
        context.munaDataStore.edit { it[Keys.VOICE_ID] = voice.voiceId }
    }

    suspend fun setLanguage(language: LanguagePreference) {
        context.munaDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.munaDataStore.edit { it[Keys.SOUND_EFFECTS] = enabled }
    }

    suspend fun setAutoReconnectEnabled(enabled: Boolean) {
        context.munaDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.munaDataStore.edit { it[Keys.ANIMATIONS] = enabled }
    }

    suspend fun setCustomDefaultAvatarUri(uri: String?) {
        context.munaDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(Keys.CUSTOM_DEFAULT_AVATAR)
            else prefs[Keys.CUSTOM_DEFAULT_AVATAR] = uri
        }
    }

    suspend fun setCustomHappyAvatarUri(uri: String?) {
        context.munaDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(Keys.CUSTOM_HAPPY_AVATAR)
            else prefs[Keys.CUSTOM_HAPPY_AVATAR] = uri
        }
    }

    suspend fun resetAvatarAssets() {
        context.munaDataStore.edit { prefs ->
            prefs.remove(Keys.CUSTOM_DEFAULT_AVATAR)
            prefs.remove(Keys.CUSTOM_HAPPY_AVATAR)
        }
    }

    suspend fun applyCloudPreferences(
        voiceId: String,
        languageCode: String,
        soundEffectsEnabled: Boolean,
        autoReconnectEnabled: Boolean,
        animationsEnabled: Boolean
    ) {
        val voice = MunaVoiceOption.entries.firstOrNull { it.voiceId == voiceId } ?: MunaVoiceOption.AOEDE
        val language = LanguagePreference.entries.firstOrNull { it.name == languageCode } ?: LanguagePreference.AUTO
        context.munaDataStore.edit { prefs ->
            prefs[Keys.VOICE_ID] = voice.voiceId
            prefs[Keys.LANGUAGE] = language.name
            prefs[Keys.SOUND_EFFECTS] = soundEffectsEnabled
            prefs[Keys.AUTO_RECONNECT] = autoReconnectEnabled
            prefs[Keys.ANIMATIONS] = animationsEnabled
        }
    }

    suspend fun setDashboardLogoUri(uri: String?) {
        context.munaDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(Keys.DASHBOARD_LOGO_URI)
            else prefs[Keys.DASHBOARD_LOGO_URI] = uri
        }
    }

    suspend fun setDashboardVideoUri(uri: String?) {
        context.munaDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.DASHBOARD_VIDEO_URI)
            } else {
                prefs[Keys.DASHBOARD_VIDEO_URI] = uri
                prefs[Keys.DASHBOARD_VIDEO_CLEARED] = false
            }
        }
    }

    suspend fun setDashboardVideoCleared(cleared: Boolean) {
        context.munaDataStore.edit { prefs ->
            prefs[Keys.DASHBOARD_VIDEO_CLEARED] = cleared
            if (cleared) {
                prefs.remove(Keys.DASHBOARD_VIDEO_URI)
            }
        }
    }

    suspend fun resetDashboardMedia() {
        context.munaDataStore.edit { prefs ->
            prefs.remove(Keys.DASHBOARD_LOGO_URI)
            prefs.remove(Keys.DASHBOARD_VIDEO_URI)
            prefs[Keys.DASHBOARD_VIDEO_CLEARED] = false
        }
    }
}
