package com.example.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

/**
 * Logs structured Firestore diagnostics (auth context, operation type, path, error message)
 * to `Log.e("FirestoreError", ...)` without leaking user secrets.
 */
fun logFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String?
) {
    val auth = runCatching { Firebase.auth }.getOrNull()
    val user = auth?.currentUser
    val providerInfo = JSONArray().apply {
        user?.providerData?.forEach { p ->
            put(
                JSONObject().apply {
                    put("providerId", p.providerId)
                    put("displayName", p.displayName ?: JSONObject.NULL)
                    put("email", p.email ?: JSONObject.NULL)
                    put("photoUrl", p.photoUrl?.toString() ?: JSONObject.NULL)
                }
            )
        }
    }
    val errInfo = JSONObject().apply {
        put("error", exception.message ?: exception.toString())
        put("operationType", operationType.value)
        put("path", path ?: JSONObject.NULL)
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid ?: JSONObject.NULL)
                put("email", user?.email ?: JSONObject.NULL)
                put("emailVerified", user?.isEmailVerified ?: JSONObject.NULL)
                put("isAnonymous", user?.isAnonymous ?: JSONObject.NULL)
                put("tenantId", user?.tenantId ?: JSONObject.NULL)
                put("providerInfo", providerInfo)
            }
        )
    }
    Log.e("FirestoreError", errInfo.toString(), exception)
}

/**
 * Logs structured Firestore error details and rethrows the exception.
 */
fun handleFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String?
): Nothing {
    logFirestoreError(exception, operationType, path)
    throw exception
}
