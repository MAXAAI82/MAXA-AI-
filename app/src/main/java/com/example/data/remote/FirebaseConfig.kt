package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * ============================================================================
 * NEXUS AI — CENTRALIZED FIREBASE SETUP & CONFIGURATION
 * ============================================================================
 *
 * Where to place your Firebase project credentials:
 *   1. Android Firebase Config JSON:
 *        app/google-services.json
 *      (Download from Firebase Console -> Project Settings -> Your Android App
 *       with package name `com.aistudio.nexusai.vkpqrm` and your SHA-1/SHA-256.)
 *
 *   2. Named Cloud Firestore Database ID:
 *        app/src/main/res/values/firebase_applet_config.xml
 *      (Defines `<string name="firestore_database_id">...</string>`.
 *       Always connect to this named database rather than `(default)`.)
 *
 *   3. Google Sign-In Web Client ID:
 *        Automatically generated into `R.string.default_web_client_id` from
 *        `app/google-services.json` (client_type = 3 OAuth Web Client).
 *
 *   4. Optional Email/Password Authentication:
 *        Enable Email/Password sign-in provider in Firebase Console ->
 *        Authentication -> Sign-in method if you wish to manage additional
 *        providers alongside Google Sign-In.
 *
 * Safety Fallback:
 *   All accessors below gracefully check configuration status so the app
 *   falls back cleanly to local-only Guest Mode instead of crashing if
 *   Firebase credentials are missing or uninitialized.
 */
object FirebaseConfig {

    private const val TAG = "FirebaseConfig"

    const val COLLECTION_APP_CONFIG = "app_config"
    const val DOC_AI_SETTINGS = "ai_settings"
    const val COLLECTION_ADMINS = "admins"
    const val COLLECTION_USERS = "users"
    const val SUBCOLLECTION_CHATS = "chats"
    const val SUBCOLLECTION_MESSAGES = "messages"

    /**
     * Returns true when FirebaseApp is initialized, a valid non-placeholder
     * Firestore database ID is present, and a Google Web Client ID is available.
     */
    fun isConfigured(context: Context): Boolean {
        return runCatching {
            val apps = FirebaseApp.getApps(context)
            if (apps.isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            val app = FirebaseApp.getApps(context).firstOrNull() ?: return false
            val projectId = app.options.projectId.orEmpty()
            if (projectId.isBlank() || projectId == "remixed-project-id") {
                return false
            }
            val dbId = getFirestoreDatabaseId(context)
            val webClientId = getWebClientId(context)
            !dbId.isNullOrBlank() && !webClientId.isNullOrBlank()
        }.getOrElse { err ->
            Log.w(TAG, "Firebase is not fully configured; using local fallback.", err)
            false
        }
    }

    /**
     * Reads the provisioned Firestore Database ID from `firebase_applet_config.xml`.
     */
    fun getFirestoreDatabaseId(context: Context): String? {
        return runCatching {
            val resId = context.resources.getIdentifier(
                "firestore_database_id",
                "string",
                context.packageName
            )
            if (resId == 0) return null
            context.getString(resId).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /**
     * Reads the Google Sign-In OAuth Web Client ID generated from `google-services.json`.
     */
    fun getWebClientId(context: Context): String? {
        return runCatching {
            val resId = context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName
            )
            if (resId == 0) return null
            context.getString(resId).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /**
     * Returns the named FirebaseFirestore instance configured for Nexus AI.
     * Always passes the provisioned database ID rather than connecting to `(default)`.
     */
    fun getFirestore(context: Context): FirebaseFirestore? {
        if (!isConfigured(context)) return null
        val dbId = getFirestoreDatabaseId(context) ?: return null
        return runCatching {
            FirebaseFirestore.getInstance(dbId)
        }.getOrElse { err ->
            Log.e(TAG, "Failed to obtain named Firestore instance ($dbId).", err)
            null
        }
    }

    /**
     * Returns the FirebaseAuth instance when Firebase is configured, or null otherwise.
     */
    fun getAuth(context: Context): FirebaseAuth? {
        if (!isConfigured(context)) return null
        return runCatching {
            Firebase.auth
        }.getOrElse { err ->
            Log.e(TAG, "Failed to obtain FirebaseAuth instance.", err)
            null
        }
    }
}
