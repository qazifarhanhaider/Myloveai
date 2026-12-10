package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val totalVoiceSessions: Long = 0L,
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val lastActiveAt: Date? = null
)

@Keep
@IgnoreExtraProperties
data class MunaCloudPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val assistantName: String = "Muna",
    val voiceId: String = "Aoede",
    val languageCode: String = "AUTO",
    val soundEffectsEnabled: Boolean = true,
    val autoReconnectEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
)
