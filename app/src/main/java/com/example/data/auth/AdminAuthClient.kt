package com.example.data.auth

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class AdminLoginResult {
    data class Success(
        val uid: String,
        val adminName: String,
        val sessionId: String
    ) : AdminLoginResult()

    data class Failure(
        val message: String,
        val retryAfterSeconds: Int = 0,
        val attemptsRemaining: Int? = null
    ) : AdminLoginResult()
}

data class ParsedAdminError(
    val message: String,
    val retryAfterSeconds: Int = 0,
    val attemptsRemaining: Int? = null
)

object AdminAuthClient {
    private const val TAG = "AdminAuth"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val mobileRegex = Regex("^\\+?[1-9]\\d{6,14}$")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun normalizeMobileNumber(rawMobile: String): String {
        val stripped = rawMobile.replace(Regex("[\\s\\-().]"), "").trim()
        if (stripped.isEmpty()) return ""
        return if (stripped.startsWith("+")) {
            "+" + stripped.drop(1).filter { it.isDigit() }
        } else {
            stripped.filter { it.isDigit() }
        }
    }

    fun validateAdminInput(
        adminName: String,
        mobileNumber: String,
        adminCode: String
    ): String? {
        val cleanName = adminName.trim()
        if (cleanName.length < 2 || cleanName.length > 80) {
            return "Enter the administrator name (2 to 80 characters)."
        }

        val normalizedMobile = normalizeMobileNumber(mobileNumber)
        if (!mobileRegex.matches(normalizedMobile)) {
            return "Enter a valid registered mobile number (7 to 15 digits)."
        }

        val cleanCode = adminCode.trim()
        if (cleanCode.length < 4 || cleanCode.length > 64) {
            return "Enter your administrator login code."
        }
        return null
    }

    fun buildLoginPayloadJson(
        adminName: String,
        mobileNumber: String,
        adminCode: String
    ): String = JSONObject().apply {
        put("adminName", adminName.trim())
        put("mobileNumber", normalizeMobileNumber(mobileNumber))
        put("pin", adminCode.trim())
    }.toString()

    fun hasAdminRoleClaim(claims: Map<String, Any?>): Boolean {
        val role = claims["role"] as? String
        return role == "owner"
    }

    fun validateBackendUrl(rawUrl: String): Pair<String?, String?> {
        val baseUrl = rawUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) {
            return null to "Admin login backend is not configured yet. Deploy /backend/ with ADMIN_PIN, OWNER_EMAIL, and Firebase service account credentials, then set VIDEO_BACKEND_URL."
        }
        if (!baseUrl.startsWith("https://", ignoreCase = true)) {
            return null to "Admin login requires a secure HTTPS backend URL (VIDEO_BACKEND_URL)."
        }
        return baseUrl to null
    }

    fun parseError(json: JSONObject?, httpCode: Int): ParsedAdminError {
        val errorObj = json?.optJSONObject("error")
        val code = errorObj?.optString("code").orEmpty()
        val message = errorObj?.optString("message").orEmpty()
        val details = errorObj?.optJSONObject("details")
        val retryAfter = details?.optInt("retryAfterSeconds", 0) ?: 0
        val remaining = if (details != null && details.has("attemptsRemaining")) {
            details.optInt("attemptsRemaining")
        } else {
            null
        }

        val friendlyMessage = when (code) {
            "ADMIN_INVALID_CREDENTIALS" -> {
                if (remaining != null && remaining > 0) {
                    "Invalid administrator credentials. $remaining attempt(s) remaining before temporary lockout."
                } else {
                    "Invalid administrator credentials."
                }
            }
            "ADMIN_LOCKED_OUT" -> {
                val mins = if (retryAfter > 0) ((retryAfter + 59) / 60) else 15
                "Too many failed attempts. Admin login is temporarily locked for $mins minute(s)."
            }
            "RATE_LIMIT_EXCEEDED" -> {
                "Too many admin login attempts. Please try again later."
            }
            "ADMIN_PIN_NOT_CONFIGURED" -> {
                "Admin login is not configured on the backend yet. Set ADMIN_PIN, OWNER_EMAIL, and service account credentials on the server."
            }
            "SESSION_REVOKED" -> {
                "Your administrator session has ended. Please sign in again."
            }
            else -> message.ifBlank { "Admin login failed (HTTP $httpCode)." }
        }

        return ParsedAdminError(
            message = friendlyMessage,
            retryAfterSeconds = retryAfter,
            attemptsRemaining = remaining
        )
    }

    suspend fun loginAsAdmin(
        adminName: String,
        mobileNumber: String,
        adminCode: String
    ): AdminLoginResult {
        val validationError = validateAdminInput(adminName, mobileNumber, adminCode)
        if (validationError != null) {
            return AdminLoginResult.Failure(validationError)
        }

        val (baseUrl, urlError) = validateBackendUrl(BuildConfig.VIDEO_BACKEND_URL)
        if (baseUrl == null) {
            return AdminLoginResult.Failure(urlError.orEmpty())
        }

        val payloadJson = buildLoginPayloadJson(adminName, mobileNumber, adminCode)

        val responseResult = withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("$baseUrl/api/v1/auth/admin/login")
                    .post(payloadJson.toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    if (!response.isSuccessful) {
                        val parsed = parseError(json, response.code)
                        return@withContext AdminLoginResult.Failure(
                            message = parsed.message,
                            retryAfterSeconds = parsed.retryAfterSeconds,
                            attemptsRemaining = parsed.attemptsRemaining
                        )
                    }

                    val customToken = json?.optString("customToken").orEmpty()
                    val role = json?.optString("role").orEmpty()
                    val serverAdminName = json?.optString("adminName").orEmpty().ifBlank { adminName.trim() }
                    val sessionId = json?.optString("sessionId").orEmpty()
                    if (customToken.isBlank() || role != "owner") {
                        return@withContext AdminLoginResult.Failure(
                            "Backend did not return a valid administrator session."
                        )
                    }
                    AdminLoginResult.Success(
                        uid = customToken, // temporarily carries token to sign in below
                        adminName = serverAdminName,
                        sessionId = sessionId
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Admin login request failed: ${e.javaClass.simpleName}")
                AdminLoginResult.Failure(
                    "Unable to reach the secure admin authentication backend. Check your connection and try again."
                )
            }
        }

        if (responseResult !is AdminLoginResult.Success) {
            return responseResult
        }

        val customToken = responseResult.uid
        return try {
            val authResult = Firebase.auth.signInWithCustomToken(customToken).await()
            val user = authResult.user
                ?: return AdminLoginResult.Failure("Firebase did not create an administrator session.")
            val tokenResult = user.getIdToken(true).await()
            if (!hasAdminRoleClaim(tokenResult.claims)) {
                Firebase.auth.signOut()
                return AdminLoginResult.Failure("Authenticated token is missing administrator authorization.")
            }
            AdminLoginResult.Success(
                uid = user.uid,
                adminName = (tokenResult.claims["admin_name"] as? String).orEmpty()
                    .ifBlank { responseResult.adminName },
                sessionId = (tokenResult.claims["sid"] as? String).orEmpty()
                    .ifBlank { responseResult.sessionId }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase signInWithCustomToken failed: ${e.javaClass.simpleName}")
            AdminLoginResult.Failure(
                e.localizedMessage ?: "Unable to establish administrator Firebase session."
            )
        }
    }

    suspend fun revokeAdminSessionOnBackend() {
        val (baseUrl, _) = validateBackendUrl(BuildConfig.VIDEO_BACKEND_URL)
        if (baseUrl == null) return
        val user = Firebase.auth.currentUser ?: return
        val idToken = runCatching { user.getIdToken(false).await().token }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: return

        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("$baseUrl/api/v1/auth/admin/logout")
                    .addHeader("Authorization", "Bearer $idToken")
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(request).execute().use { /* best-effort server revocation */ }
            }
        }
    }
}
