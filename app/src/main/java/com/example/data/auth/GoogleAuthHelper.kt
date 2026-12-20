package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "Auth"

/**
 * Single-flight lock preventing duplicate/overlapping Credential Manager account pickers.
 * Prevents the loop caused by rapid double taps or competing auto-sign-in / manual sign-in flows.
 */
private val isGoogleSignInInFlight = AtomicBoolean(false)

/**
 * Returns true if the Credential Manager custom credential type represents a Google ID token.
 * Handles both standard One Tap (`TYPE_GOOGLE_ID_TOKEN_CREDENTIAL`) and Sign in with Google
 * button (`TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL`).
 */
internal fun isSupportedGoogleIdCredentialType(type: String): Boolean {
    return type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ||
        type == TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
}

/**
 * Safely extracts the Google ID token without ever logging the raw token value.
 * Throws [GoogleIdTokenParsingException] if the bundle is malformed.
 */
internal fun extractGoogleIdToken(credential: Credential): String? {
    return when {
        credential is GoogleIdTokenCredential -> credential.idToken
        credential is CustomCredential && isSupportedGoogleIdCredentialType(credential.type) -> {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        }
        else -> null
    }
}

/**
 * Distinguishes genuine user dismissal from Play Services / OAuth / SHA errors that
 * Android Credential Manager frequently wraps in [GetCredentialCancellationException].
 *
 * Returns a readable error message with the diagnostic detail when this looks like a
 * real failure, or `null` when it appears to be a plain user cancellation/dismissal.
 */
internal fun classifyGoogleCredentialCancellation(
    errorMessage: String?,
    exceptionMessage: String?,
    errorType: String? = null
): String? {
    val combined = listOfNotNull(errorMessage, exceptionMessage)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" | ")
    val lower = combined.lowercase()

    if (lower.isEmpty()) return null

    val indicatesRealFailure = listOf(
        "28444",
        "12500",
        "12501",
        "developer console",
        "not set up",
        "sha-1",
        "sha1",
        "sha-256",
        "sha256",
        "fingerprint",
        "reauth",
        "mismatch",
        "configuration",
        "configured",
        "api_not_connected",
        "network",
        "timeout",
        "internal error",
        "cannot find a matching credential",
        "getcredentialfailed",
        "status code: 10",
        "[10]",
        "error code 10",
        "[16]",
        "status code: 16"
    ).any { lower.contains(it) }

    if (!indicatesRealFailure) return null

    val codeSuffix = errorType?.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
    return "Google Sign-In failed$codeSuffix: $combined"
}

/**
 * Maps FirebaseAuthException error codes to clear user-facing diagnostics with the exact code.
 */
internal fun formatFirebaseGoogleAuthError(
    errorCode: String?,
    localizedMessage: String?
): String {
    val code = errorCode.orEmpty().ifBlank { "UNKNOWN_AUTH_ERROR" }
    val detail = localizedMessage?.trim().orEmpty()
    return when (code) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Google Sign-In is not enabled in Firebase Authentication ($code)."
        "ERROR_INVALID_CREDENTIAL" ->
            "Google credential was rejected by Firebase ($code). Check Web Client ID and SHA fingerprints."
        "ERROR_USER_DISABLED" ->
            "This account has been disabled ($code). Contact the administrator."
        "ERROR_APP_NOT_AUTHORIZED" ->
            "This app build is not authorized for Firebase Authentication ($code). Verify package name and SHA-1/SHA-256."
        "ERROR_API_KEY_INVALID" ->
            "Firebase API key is invalid or restricted ($code)."
        "ERROR_NETWORK_REQUEST_FAILED" ->
            "Network error while authenticating with Firebase ($code). Check your internet connection."
        "ERROR_USER_MISMATCH" ->
            "The selected Google account does not match the previously signed-in user ($code)."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "An account already exists with this email using a different sign-in method ($code)."
        else ->
            if (detail.isNotBlank()) "$detail ($code)" else "Firebase rejected Google Sign-In ($code)."
    }
}

/**
 * Returns true ONLY for explicit security/revocation failures where the persisted session
 * must be cleared. Never returns true for offline/network errors so persistent login
 * survives weeks/months of offline or flaky connections.
 */
internal fun shouldForceSignOutOnTokenError(errorCode: String?): Boolean {
    return errorCode in setOf(
        "ERROR_USER_DISABLED",
        "ERROR_USER_NOT_FOUND",
        "ERROR_USER_TOKEN_EXPIRED",
        "ERROR_INVALID_USER_TOKEN",
        "ERROR_REQUIRES_RECENT_LOGIN"
    )
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun ensureFirebaseAppInitialized(context: Context) {
    val appContext = context.applicationContext
    if (FirebaseApp.getApps(appContext).isEmpty()) {
        FirebaseApp.initializeApp(appContext)
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    ensureFirebaseAppInitialized(context)
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    if (!isGoogleSignInInFlight.compareAndSet(false, true)) {
        Log.d(TAG, "Skipping auto sign-in because a Google Sign-In request is already active.")
        return
    }
    val activity = context.findActivity() ?: run {
        isGoogleSignInInFlight.set(false)
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        isGoogleSignInInFlight.set(false)
        onUnauthenticated()
        return
    }
    if (clientId.isBlank()) {
        isGoogleSignInInFlight.set(false)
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
            val credential = credentialManager.getCredential(activity, request).credential
            val idToken = extractGoogleIdToken(credential)?.trim()
            if (!idToken.isNullOrBlank()) {
                val authResult = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .await()
                val user = authResult.user
                if (user != null && user.uid.isNotBlank()) {
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } else {
                Log.w(TAG, "Auto sign-in received unsupported credential type: ${credential.type}")
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Auto sign-in unavailable: ${e.javaClass.simpleName}: ${e.message}")
            onUnauthenticated()
        } finally {
            isGoogleSignInInFlight.set(false)
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    ensureFirebaseAppInitialized(context)

    // If a valid Firebase session already exists, restore it immediately without reopening the picker.
    if (Firebase.auth.currentUser != null) {
        Log.i(TAG, "Existing Firebase session detected; skipping Google Account Picker.")
        onAuthSuccess()
        return
    }

    if (!isGoogleSignInInFlight.compareAndSet(false, true)) {
        Log.w(TAG, "Ignored duplicate Google Sign-In click while a request is already running.")
        return
    }

    val activity = context.findActivity() ?: run {
        isGoogleSignInInFlight.set(false)
        onAuthError("Unable to launch Google Sign-In without an Activity context (NO_ACTIVITY).")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (e: Exception) {
        isGoogleSignInInFlight.set(false)
        Log.e(TAG, "default_web_client_id resource missing", e)
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found in google-services.json (MISSING_WEB_CLIENT_ID).")
        return
    }
    if (clientId.isBlank()) {
        isGoogleSignInInFlight.set(false)
        onAuthError("Google Sign-In is missing its Web OAuth Client ID (EMPTY_WEB_CLIENT_ID).")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            Log.i(TAG, "Launching Google Account Picker (single-flight).")
            val credential = credentialManager.getCredential(activity, request).credential
            val idToken = extractGoogleIdToken(credential)?.trim()

            if (idToken == null) {
                Log.e(TAG, "Unsupported credential type returned: ${credential.type}")
                onAuthError("Unexpected credential type returned by Google Sign-In (${credential.type}).")
                return@launch
            }
            if (idToken.isBlank()) {
                Log.e(TAG, "Google returned an empty ID token (credential type=${credential.type}).")
                onAuthError("Google Sign-In returned an empty ID token (EMPTY_ID_TOKEN).")
                return@launch
            }

            Log.i(TAG, "Google ID token received (type=${credential.type}); exchanging with Firebase Auth.")
            val authResult = Firebase.auth
                .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .await()
            val signedInUser = authResult.user
            if (signedInUser == null || signedInUser.uid.isBlank()) {
                Log.e(TAG, "Firebase signInWithCredential completed without a valid user.")
                onAuthError("Firebase Authentication completed without a valid user session (NULL_FIREBASE_USER).")
                return@launch
            }

            Log.i(TAG, "Firebase Google Sign-In succeeded (uid=${signedInUser.uid}).")
            onAuthSuccess()
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "Failed to parse Google ID token bundle", e)
            onAuthError("Could not parse Google Sign-In credential (GOOGLE_ID_TOKEN_PARSE_ERROR): ${e.message.orEmpty()}")
        } catch (e: GetCredentialCancellationException) {
            val classifiedError = classifyGoogleCredentialCancellation(
                errorMessage = e.errorMessage?.toString(),
                exceptionMessage = e.message,
                errorType = e.type
            )
            Log.w(
                TAG,
                "Google Sign-In cancelled/interrupted: type=${e.type}, errorMessage=${e.errorMessage}, message=${e.message}",
                e
            )
            if (classifiedError != null) {
                onAuthError(classifiedError)
            } else {
                onAuthCancelled()
            }
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available on device: ${e.type} - ${e.errorMessage}", e)
            onAuthError(
                "No Google account found on this device or Play Services needs attention (${e.type}). " +
                    "Add a Google account in Settings or use Mobile/Email OTP."
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.w(TAG, "Credential Manager unsupported on this device: ${e.type}", e)
            onAuthError(
                "Google Sign-In is unavailable on this device (${e.type}). " +
                    "Google Play Services may be missing or outdated. Use Mobile OTP or Email Login instead."
            )
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                ?: e.message?.takeIf { it.isNotBlank() }
                ?: "Check Google Play Services and SHA-1/SHA-256 configuration."
            Log.e(TAG, "Google Credential Manager error: type=${e.type}, detail=$detail", e)
            onAuthError("Google Sign-In error [${e.type}]: $detail")
        } catch (e: FirebaseNetworkException) {
            Log.w(TAG, "Network error during Google Sign-In", e)
            onAuthError("Network error while signing in with Google (NETWORK_ERROR). Check your internet connection and try again.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.e(TAG, "Invalid Firebase Google credential: code=${e.errorCode}", e)
            onAuthError(formatFirebaseGoogleAuthError(e.errorCode, e.localizedMessage))
        } catch (e: FirebaseAuthUserCollisionException) {
            Log.e(TAG, "Firebase account collision during Google Sign-In: code=${e.errorCode}", e)
            onAuthError(formatFirebaseGoogleAuthError(e.errorCode, e.localizedMessage))
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "Firebase Google Sign-In failed: code=${e.errorCode}", e)
            onAuthError(formatFirebaseGoogleAuthError(e.errorCode, e.localizedMessage))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected Google Sign-In failure: ${e.javaClass.simpleName}", e)
            onAuthError(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?.let { "$it (${e.javaClass.simpleName})" }
                    ?: "Google Sign-In failed (${e.javaClass.simpleName})."
            )
        } finally {
            isGoogleSignInInFlight.set(false)
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                isGoogleSignInInFlight.set(false)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
