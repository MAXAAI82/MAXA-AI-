package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthWebException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GoogleSignInOutcome {
    data class Success(val user: AuthUserInfo) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class FallbackToGuest(val reason: String) : GoogleSignInOutcome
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
 * If Credential Manager fails due to missing SHA-1 / Web Client ID, displays a clear Toast
 * and smoothly falls back to Firebase Auth Google OAuth or Guest mode.
 */
object GoogleAuthHelper {

    private const val TAG = "Auth"

    /**
     * Interactive "Sign in with Google" flow triggered by user tap.
     */
    suspend fun signInWithGoogle(context: Context): GoogleSignInOutcome {
        val auth = FirebaseConfig.getAuth(context)
            ?: return GoogleSignInOutcome.FallbackToGuest(
                "Google Sign-In unavailable: Firebase is not configured on this build. Continuing as Guest."
            )
        val activity = context.findActivity()
            ?: return GoogleSignInOutcome.Error("Unable to launch Google Sign-In from this screen.")

        val webClientId = FirebaseConfig.getWebClientId(context)
        if (webClientId.isNullOrBlank()) {
            val missingIdMsg =
                "Google Sign-In Web Client ID is missing — trying Firebase Auth sign-in…"
            showToast(context, missingIdMsg)
            return attemptFirebaseOAuthOrGuest(
                activity = activity,
                auth = auth,
                primaryFailureSummary = "Google Sign-In failed: Web Client ID is missing in google-services.json."
            )
        }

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
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.w(TAG, "Credential Manager returned NoCredentialException", e)
            val reason = diagnoseCredentialManagerError(e)
            showToast(context, "$reason Trying Firebase Auth…")
            attemptFirebaseOAuthOrGuest(
                activity = activity,
                auth = auth,
                primaryFailureSummary = reason
            )
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In via Credential Manager failed", e)
            val reason = diagnoseCredentialManagerError(e)
            showToast(context, "$reason Trying Firebase Auth…")
            attemptFirebaseOAuthOrGuest(
                activity = activity,
                auth = auth,
                primaryFailureSummary = reason
            )
        }
    }

    /**
     * Falls back to Firebase Auth web OAuth (`google.com`) which works even when the APK's
     * signing SHA-1 is not registered in Firebase Console. If that also cannot complete,
     * smoothly falls back to Guest mode with a clear reason.
     */
    private suspend fun attemptFirebaseOAuthOrGuest(
        activity: Activity,
        auth: FirebaseAuth,
        primaryFailureSummary: String
    ): GoogleSignInOutcome {
        return try {
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            val pendingTask = auth.pendingAuthResult
            val authResult = if (pendingTask != null) {
                pendingTask.await()
            } else {
                auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            val firebaseUser = authResult.user
            if (firebaseUser != null) {
                GoogleSignInOutcome.Success(firebaseUser.toAuthUserInfo())
            } else {
                GoogleSignInOutcome.Error(
                    "$primaryFailureSummary You can tap \"Continue as Guest\" below to start immediately."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthWebException) {
            val code = e.errorCode.uppercase()
            if (code.contains("CANCELED") || code.contains("CANCELLED")) {
                Log.w(TAG, "Firebase Auth Google OAuth cancelled by user")
                GoogleSignInOutcome.Cancelled
            } else {
                Log.e(TAG, "Firebase Auth OAuth fallback failed ($code)", e)
                GoogleSignInOutcome.Error(
                    "$primaryFailureSummary You can tap \"Continue as Guest\" below to start immediately."
                )
            }
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("canceled", ignoreCase = true) ||
                msg.contains("cancelled", ignoreCase = true)
            ) {
                Log.w(TAG, "Firebase Auth Google OAuth cancelled by user")
                GoogleSignInOutcome.Cancelled
            } else {
                Log.e(TAG, "Firebase Auth OAuth fallback failed", e)
                GoogleSignInOutcome.Error(
                    "$primaryFailureSummary You can tap \"Continue as Guest\" below to start immediately."
                )
            }
        }
    }

    private fun diagnoseCredentialManagerError(error: Exception): String {
        val raw = "${error.javaClass.simpleName}: ${error.localizedMessage.orEmpty()}".lowercase()
        return when {
            raw.contains("developer_error") ||
                raw.contains("10:") ||
                raw.contains("code 10") ||
                raw.contains("28436") ||
                raw.contains("sha") ||
                raw.contains("fingerprint") ||
                raw.contains("reauth") ||
                raw.contains("client_id") ||
                raw.contains("client id") ||
                raw.contains("invalid_client") ||
                raw.contains("cannot find a matching credential") -> {
                "Google Sign-In requires this APK's SHA-1 fingerprint & Web Client ID in Firebase Console."
            }

            error is NoCredentialException -> {
                "No matching Google credential found (check device Google account or Firebase SHA-1 / Web Client ID)."
            }

            else -> {
                val detail = error.localizedMessage?.take(100)?.takeIf { it.isNotBlank() }
                    ?: "SHA-1 or Web Client ID configuration error"
                "Google Sign-In failed: $detail."
            }
        }
    }

    private suspend fun showToast(context: Context, message: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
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
