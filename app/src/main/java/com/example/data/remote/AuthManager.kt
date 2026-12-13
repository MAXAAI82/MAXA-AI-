package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GoogleSignInOutcome {
    data class Success(val user: AuthUserInfo) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

/**
 * Unwraps nested Compose/Hilt ContextWrappers to obtain the host Activity required
 * by Jetpack Credential Manager.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseUser.toAuthUserInfo(): AuthUserInfo = AuthUserInfo(
    uid = uid,
    displayName = displayName?.trim()?.takeIf { it.isNotEmpty() }
        ?: email?.substringBefore("@")?.takeIf { it.isNotBlank() }
        ?: "MAXA User",
    email = email,
    photoUrl = photoUrl?.toString(),
    isGuest = false
)

/**
 * Production Google Sign-In helper using Jetpack Credential Manager + Firebase Auth.
 * Falls back safely when Firebase is unconfigured.
 */
object GoogleAuthHelper {

    private const val TAG = "Auth"

    /**
     * Interactive "Sign in with Google" flow triggered by user tap.
     */
    suspend fun signInWithGoogle(context: Context): GoogleSignInOutcome {
        val auth = FirebaseConfig.getAuth(context)
            ?: return GoogleSignInOutcome.Error(
                "Firebase is not configured yet. Add google-services.json or continue as Guest."
            )
        val webClientId = FirebaseConfig.getWebClientId(context)
            ?: return GoogleSignInOutcome.Error(
                "Google Sign-In Web Client ID is missing. Continue as Guest or verify google-services.json."
            )
        val activity = context.findActivity()
            ?: return GoogleSignInOutcome.Error("Unable to launch Google Sign-In from this screen.")

        val credentialManager = CredentialManager.create(activity)
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        return try {
            val result = credentialManager.getCredential(
                context = activity,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(
                    googleIdTokenCredential.idToken,
                    null
                )
                val authResult = auth.signInWithCredential(firebaseCredential).await()
                val firebaseUser = authResult.user
                    ?: return GoogleSignInOutcome.Error("Google Sign-In succeeded but no user profile was returned.")
                GoogleSignInOutcome.Success(firebaseUser.toAuthUserInfo())
            } else {
                GoogleSignInOutcome.Error("Unsupported credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled by user")
            GoogleSignInOutcome.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google accounts available on device", e)
            GoogleSignInOutcome.Error(
                "No Google account found on this device. Add a Google account or continue as Guest."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            GoogleSignInOutcome.Error(
                e.localizedMessage ?: "Google Sign-In failed. Please try again or continue as Guest."
            )
        }
    }

    /**
     * Silent auto sign-in for returning authorized Google accounts on app startup.
     * Uses a separate [GetGoogleIdOption] request (never mixed with [GetSignInWithGoogleOption]).
     */
    suspend fun attemptAutoSignIn(context: Context): AuthUserInfo? {
        val auth = FirebaseConfig.getAuth(context) ?: return null
        auth.currentUser?.let { return it.toAuthUserInfo() }
        val webClientId = FirebaseConfig.getWebClientId(context) ?: return null
        val activity = context.findActivity() ?: return null

        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(
                context = activity,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(
                    googleIdTokenCredential.idToken,
                    null
                )
                auth.signInWithCredential(firebaseCredential).await().user?.toAuthUserInfo()
            } else {
                null
            }
        } catch (_: NoCredentialException) {
            null
        } catch (_: GetCredentialCancellationException) {
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Silent auto sign-in unavailable: ${e.message}")
            null
        }
    }

    /**
     * Clears Credential Manager state BEFORE signing out of Firebase Auth inside NonCancellable
     * so navigation teardown never leaves a stale auto-login loop.
     */
    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            runCatching {
                val credentialManager = CredentialManager.create(context)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { err ->
                Log.w(TAG, "Credential Manager clearCredentialState skipped: ${err.message}")
            }
            runCatching {
                FirebaseConfig.getAuth(context)?.signOut()
            }.onFailure { err ->
                Log.w(TAG, "Firebase signOut skipped: ${err.message}")
            }
        }
    }
}
