package com.example.ui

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
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    return try {
        context.getString(com.example.R.string.default_web_client_id).trim().takeIf {
            it.isNotEmpty() && !it.startsWith("placeholder", ignoreCase = true)
        }
    } catch (_: Exception) {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) null else context.getString(resId).trim().takeIf { it.isNotEmpty() }
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit = {},
    onUnauthenticated: () -> Unit = {}
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val targetContext = context.findActivity() ?: context
            val cred = credentialManager.getCredential(
                request = request,
                context = targetContext
            ).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

suspend fun clearGoogleCredentialState(context: Context) {
    try {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
    }
}

fun launchGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit
) {
    scope.launch {
        try {
            val targetActivity = (context as? Activity) ?: context.findActivity()
            if (targetActivity == null) {
                Log.e("Auth", "Cannot launch Google Sign-In: Active Activity context not found")
                onAuthError("ක්‍රියාකාරී Activity context හමු නොවීය. කරුණාකර නැවත උත්සාහ කරන්න.")
                return@launch
            }
            val clientId = resolveDefaultWebClientId(targetActivity)
            if (clientId == null) {
                onAuthError("Firebase වින්‍යාසය (default_web_client_id) සොයාගත නොහැක.")
                return@launch
            }

            var idToken: String? = null

            // Primary attempt: GetSignInWithGoogleOption
            try {
                val googleIdOption = GetSignInWithGoogleOption.Builder(clientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = credentialManager.getCredential(
                    request = request,
                    context = targetActivity
                )
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                }
            } catch (e: GetCredentialCancellationException) {
                val detail = e.message?.trim().orEmpty()
                Log.w("Auth", "GetSignInWithGoogleOption cancelled/dropped: $detail", e)
                if (detail.contains("16") || detail.contains("10") || detail.contains("DEVELOPER_ERROR") || detail.contains("reauth", ignoreCase = true)) {
                    onAuthError("Google Play Services දෝෂයකි ($detail). කරුණාකර Play Services යාවත්කාලීන කර නැවත උත්සාහ කරන්න.")
                    return@launch
                }
                val isExplicitUserDismiss = detail.contains("user cancel", ignoreCase = true) || detail.contains("TYPE_USER_CANCELED", ignoreCase = true) || detail.contains("28436")
                if (!isExplicitUserDismiss) {
                    // Try GetGoogleIdOption fallback
                    try {
                        val fallbackOption = GetGoogleIdOption.Builder()
                            .setServerClientId(clientId)
                            .setFilterByAuthorizedAccounts(false)
                            .setAutoSelectEnabled(false)
                            .build()
                        val fallbackRequest = GetCredentialRequest.Builder()
                            .addCredentialOption(fallbackOption)
                            .build()
                        val fallbackResult = credentialManager.getCredential(
                            request = fallbackRequest,
                            context = targetActivity
                        )
                        val cred2 = fallbackResult.credential
                        if (cred2 is CustomCredential && cred2.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                            idToken = GoogleIdTokenCredential.createFrom(cred2.data).idToken
                        }
                    } catch (e2: GetCredentialCancellationException) {
                        val msg2 = e2.message?.trim().orEmpty()
                        Log.w("Auth", "GetGoogleIdOption fallback also cancelled: $msg2", e2)
                        if (msg2.contains("16") || msg2.contains("10") || msg2.contains("DEVELOPER_ERROR")) {
                            onAuthError("Google Play Services දෝෂයකි ($msg2).")
                            return@launch
                        } else if (msg2.isNotBlank() && !msg2.contains("user cancel", ignoreCase = true) && !msg2.contains("TYPE_USER_CANCELED", ignoreCase = true)) {
                            onAuthError("Google Sign-In අසාර්ථක විය ($msg2).")
                            return@launch
                        } else {
                            onAuthCancelled()
                            return@launch
                        }
                    }
                } else {
                    onAuthCancelled()
                    return@launch
                }
            }

            if (idToken != null) {
                val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                Firebase.auth.signInWithCredential(authCredential).await()
                onAuthSuccess()
            } else {
                onAuthError("Google ID Token ලබාගැනීමට නොහැකි විය.")
            }
        } catch (e: NoCredentialException) {
            Log.e("Auth", "No credential available", e)
            onAuthError("දුරකථනයේ Google ගිණුමක් හමු නොවීය. කරුණාකර ඔබගේ දුරකථනයේ Google ගිණුමකට ලොග් වී නැවත උත්සාහ කරන්න.")
        } catch (e: Exception) {
            Log.e("Auth", "Google sign in error", e)
            val msg = e.localizedMessage ?: "Google හරහා පිවිසීම අසාර්ථක විය."
            onAuthError(msg)
        }
    }
}
