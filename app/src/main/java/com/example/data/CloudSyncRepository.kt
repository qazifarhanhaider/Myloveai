package com.example.data

import com.example.model.LanguagePreference
import com.example.model.MunaCloudPreferences
import com.example.model.MunaSettings
import com.example.model.MunaVoiceOption
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in to access cloud storage.")
    }

    private fun userDocRef(uid: String) = firestore.collection("users").document(uid)

    private fun prefsDocRef(uid: String) =
        userDocRef(uid).collection("preferences").document(PREFS_DOC_ID)

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val safeName = (user.displayName ?: "").trim().take(MAX_DISPLAY_NAME_LEN)
            val safeEmail = (user.email ?: "").trim().take(MAX_EMAIL_LEN)
            val docRef = userDocRef(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createMap = mapOf(
                    "uid" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "totalVoiceSessions" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            } else {
                val updateMap = mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementVoiceSessionCount(): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid"
        return try {
            val docRef = userDocRef(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val user = auth.currentUser
                val createMap = mapOf(
                    "uid" to uid,
                    "displayName" to (user?.displayName ?: "").trim().take(MAX_DISPLAY_NAME_LEN),
                    "email" to (user?.email ?: "").trim().take(MAX_EMAIL_LEN),
                    "totalVoiceSessions" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            } else {
                docRef.update(
                    mapOf(
                        "totalVoiceSessions" to FieldValue.increment(1L),
                        "lastActiveAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<Result<UserProfile?>> {
        val path = "users/$uid"
        return userDocRef(uid)
            .snapshots()
            .map { snapshot ->
                val profile = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(profile)
            }
            .catch { e ->
                FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, path)
                emit(Result.failure(e))
            }
    }

    fun observePreferences(uid: String): Flow<Result<MunaCloudPreferences?>> {
        val path = "users/$uid/preferences/$PREFS_DOC_ID"
        return prefsDocRef(uid)
            .snapshots()
            .map { snapshot ->
                val prefs = snapshot.toObject(
                    MunaCloudPreferences::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(prefs)
            }
            .catch { e ->
                FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, path)
                emit(Result.failure(e))
            }
    }

    suspend fun savePreferences(settings: MunaSettings): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/preferences/$PREFS_DOC_ID"
        val assistantName = settings.assistantName.trim().ifBlank { "Muna" }.take(MAX_ASSISTANT_NAME_LEN)
        val voiceId = MunaVoiceOption.entries
            .firstOrNull { it == settings.voice }?.voiceId ?: MunaVoiceOption.AOEDE.voiceId
        val languageCode = LanguagePreference.entries
            .firstOrNull { it == settings.language }?.name ?: LanguagePreference.AUTO.name

        return try {
            val docRef = prefsDocRef(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createMap = mapOf(
                    "userId" to uid,
                    "assistantName" to assistantName,
                    "voiceId" to voiceId,
                    "languageCode" to languageCode,
                    "soundEffectsEnabled" to settings.soundEffectsEnabled,
                    "autoReconnectEnabled" to settings.autoReconnectEnabled,
                    "animationsEnabled" to settings.animationsEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            } else {
                val updateMap = mapOf(
                    "assistantName" to assistantName,
                    "voiceId" to voiceId,
                    "languageCode" to languageCode,
                    "soundEffectsEnabled" to settings.soundEffectsEnabled,
                    "autoReconnectEnabled" to settings.autoReconnectEnabled,
                    "animationsEnabled" to settings.animationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val PREFS_DOC_ID = "muna"
        private const val MAX_DISPLAY_NAME_LEN = 120
        private const val MAX_EMAIL_LEN = 200
        private const val MAX_ASSISTANT_NAME_LEN = 40
    }
}
