package com.example.data.auth

import android.util.Log
import android.util.Patterns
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

sealed class EmailOtpSendResult {
    data class Sent(
        val maskedEmail: String,
        val expiresInSeconds: Int,
        val resendAfterSeconds: Int
    ) : EmailOtpSendResult()

    data class Failure(
        val message: String,
        val retryAfterSeconds: Int = 0
    ) : EmailOtpSendResult()
}

sealed class EmailOtpVerifyResult {
    data object Success : EmailOtpVerifyResult()
    data class Failure(val message: String) : EmailOtpVerifyResult()
}

object EmailOtpAuthClient {
    private const val TAG = "EmailOtpAuth"
    const val DEFAULT_RESEND_COOLDOWN_SECONDS = 60

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun validateEmail(rawEmail: String): String? {
        val trimmed = rawEmail.trim()
        if (trimmed.isBlank()) {
            return "Enter your Gmail or email address."
        }
        if (trimmed.length > 254 || !Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
            return "Enter a valid email address (for example, name@gmail.com)."
        }
        return null
    }

    suspend fun sendOtp(rawEmail: String): EmailOtpSendResult {
        val validationError = validateEmail(rawEmail)
        if (validationError != null) {
            return EmailOtpSendResult.Failure(validationError)
        }

        val baseUrl = resolveConfiguredBackendUrl()
            ?: return EmailOtpSendResult.Failure(
                "Email OTP backend is not configured yet. Deploy /backend/ with EMAIL_FROM, SMTP or RESEND_API_KEY, and Firebase Service Account credentials, then set VIDEO_BACKEND_URL."
            )

        if (!baseUrl.startsWith("https://", ignoreCase = true)) {
            return EmailOtpSendResult.Failure(
                "Email OTP requires a secure HTTPS backend URL (VIDEO_BACKEND_URL)."
            )
        }

        return withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("email", rawEmail.trim().lowercase())
                }.toString()

                val request = Request.Builder()
                    .url("$baseUrl/api/v1/auth/email/send-otp")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    if (!response.isSuccessful) {
                        val parsed = parseError(json, response.code)
                        return@withContext EmailOtpSendResult.Failure(
                            message = parsed.first,
                            retryAfterSeconds = parsed.second
                        )
                    }

                    EmailOtpSendResult.Sent(
                        maskedEmail = json?.optString("maskedEmail").orEmpty().ifBlank { rawEmail.trim() },
                        expiresInSeconds = json?.optInt("expiresInSeconds", 300) ?: 300,
                        resendAfterSeconds = json?.optInt("resendAfterSeconds", DEFAULT_RESEND_COOLDOWN_SECONDS)
                            ?: DEFAULT_RESEND_COOLDOWN_SECONDS
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to request email OTP: ${e.javaClass.simpleName}")
                EmailOtpSendResult.Failure(
                    "Unable to reach the Email OTP service. Check your connection and backend URL."
                )
            }
        }
    }

    suspend fun verifyOtpAndSignIn(
        rawEmail: String,
        otpCode: String
    ): EmailOtpVerifyResult {
        val validationError = validateEmail(rawEmail)
        if (validationError != null) {
            return EmailOtpVerifyResult.Failure(validationError)
        }

        val cleanCode = otpCode.filter { it.isDigit() }
        if (cleanCode.length != 6) {
            return EmailOtpVerifyResult.Failure("Enter the 6-digit OTP sent to your email inbox.")
        }

        val baseUrl = resolveConfiguredBackendUrl()
            ?: return EmailOtpVerifyResult.Failure(
                "Email OTP backend is not configured yet. Configure VIDEO_BACKEND_URL first."
            )

        if (!baseUrl.startsWith("https://", ignoreCase = true)) {
            return EmailOtpVerifyResult.Failure(
                "Email OTP requires a secure HTTPS backend URL (VIDEO_BACKEND_URL)."
            )
        }

        val customToken: String = withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("email", rawEmail.trim().lowercase())
                    put("code", cleanCode)
                }.toString()

                val request = Request.Builder()
                    .url("$baseUrl/api/v1/auth/email/verify-otp")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    if (!response.isSuccessful) {
                        val parsed = parseError(json, response.code)
                        return@withContext "ERROR:${parsed.first}"
                    }
                    json?.optString("customToken").orEmpty()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to verify email OTP: ${e.javaClass.simpleName}")
                "ERROR:Unable to reach the Email OTP service. Check your connection and try again."
            }
        }

        if (customToken.startsWith("ERROR:")) {
            return EmailOtpVerifyResult.Failure(customToken.removePrefix("ERROR:"))
        }
        if (customToken.isBlank()) {
            return EmailOtpVerifyResult.Failure("Email verification did not return a valid session token.")
        }

        return try {
            Firebase.auth.signInWithCustomToken(customToken).await()
            EmailOtpVerifyResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase signInWithCustomToken failed: ${e.javaClass.simpleName}")
            EmailOtpVerifyResult.Failure(
                e.localizedMessage ?: "Unable to complete Firebase sign-in after email verification."
            )
        }
    }

    private fun resolveConfiguredBackendUrl(): String? {
        val url = BuildConfig.VIDEO_BACKEND_URL.trim().trimEnd('/')
        return url.ifBlank { null }
    }

    private fun parseError(json: JSONObject?, httpCode: Int): Pair<String, Int> {
        val errorObj = json?.optJSONObject("error")
        val code = errorObj?.optString("code").orEmpty()
        val message = errorObj?.optString("message").orEmpty()
        val details = errorObj?.optJSONObject("details")
        val retryAfter = details?.optInt("retryAfterSeconds", 0) ?: 0

        val friendlyMessage = when (code) {
            "INVALID_EMAIL" -> "Please enter a valid email address."
            "OTP_INCORRECT" -> message.ifBlank { "Incorrect 6-digit OTP. Check the code and try again." }
            "OTP_EXPIRED" -> "This OTP has expired. Tap Resend OTP to receive a fresh code."
            "OTP_COOLDOWN_ACTIVE" -> message.ifBlank { "Please wait before requesting another OTP." }
            "OTP_ATTEMPTS_EXCEEDED" -> "Too many incorrect OTP attempts. Tap Resend OTP to request a new code."
            "EMAIL_OTP_NOT_CONFIGURED" -> message.ifBlank {
                "Email OTP service is not configured on the backend yet."
            }
            "RATE_LIMIT_EXCEEDED" -> "Too many requests. Please wait a minute before trying again."
            else -> message.ifBlank { "Email authentication failed (HTTP $httpCode)." }
        }

        return friendlyMessage to retryAfter
    }
}
