package com.example.security

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthAttemptResult {
    data class Success(val user: FirebaseUser) : AuthAttemptResult
    data object Cancelled : AuthAttemptResult
    data object NoSavedCredentials : AuthAttemptResult
    data class Error(val message: String) : AuthAttemptResult
}

object AuthHelper {
    private const val TAG = "Auth"

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        val auth = Firebase.auth
        trySend(auth.currentUser)
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    suspend fun attemptAutoSignIn(context: Context): AuthAttemptResult {
        return try {
            val serverClientId = context.getString(R.string.default_web_client_id)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val credentialManager = CredentialManager.create(context)
            val response = credentialManager.getCredential(
                request = request,
                context = context
            )
            completeFirebaseSignIn(response.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No authorized Google credentials available for silent sign-in.")
            AuthAttemptResult.NoSavedCredentials
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Silent Google sign-in was cancelled by the user.")
            AuthAttemptResult.Cancelled
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Silent Google sign-in did not complete: ${e.message}")
            AuthAttemptResult.NoSavedCredentials
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected failure during silent Google sign-in", e)
            AuthAttemptResult.NoSavedCredentials
        }
    }

    suspend fun signInWithGoogle(context: Context): AuthAttemptResult {
        return try {
            val serverClientId = context.getString(R.string.default_web_client_id)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val credentialManager = CredentialManager.create(context)
            val response = credentialManager.getCredential(
                request = request,
                context = context
            )
            completeFirebaseSignIn(response.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In sheet cancelled by user.")
            AuthAttemptResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available on device for sign-in.", e)
            AuthAttemptResult.Error("No Google account found on this device. Add a Google account in system settings to continue.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager sign-in failed", e)
            AuthAttemptResult.Error(e.errorMessage?.toString() ?: "Google Sign-In could not be completed. Please try again.")
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google Sign-In failed", e)
            AuthAttemptResult.Error(e.localizedMessage ?: "Sign-in failed. Check your internet connection and try again.")
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential manager state on sign out", e)
            }
            Firebase.auth.signOut()
        }
    }

    private suspend fun completeFirebaseSignIn(credential: androidx.credentials.Credential): AuthAttemptResult {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user
                ?: return AuthAttemptResult.Error("Signed in with Google, but Firebase user session was unavailable.")
            return AuthAttemptResult.Success(user)
        }
        return AuthAttemptResult.Error("Unsupported credential type returned.")
    }
}
