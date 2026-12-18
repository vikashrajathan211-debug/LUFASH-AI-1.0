package com.example.data.auth

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class CountryDialCode(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val minDigits: Int,
    val maxDigits: Int
)

val SUPPORTED_COUNTRY_CODES = listOf(
    CountryDialCode("IN", "India", "+91", 10, 10),
    CountryDialCode("US", "United States", "+1", 10, 10),
    CountryDialCode("GB", "United Kingdom", "+44", 10, 11),
    CountryDialCode("AE", "UAE", "+971", 9, 9),
    CountryDialCode("SG", "Singapore", "+65", 8, 8),
    CountryDialCode("AU", "Australia", "+61", 9, 9),
    CountryDialCode("DE", "Germany", "+49", 10, 11),
    CountryDialCode("JP", "Japan", "+81", 10, 10)
)

object PhoneAuthHelper {
    private const val TAG = "PhoneAuth"
    const val RESEND_COOLDOWN_SECONDS = 60

    fun validatePhoneNumber(country: CountryDialCode, rawDigits: String): String? {
        val digits = rawDigits.filter { it.isDigit() }
        if (digits.isBlank()) {
            return "Enter your mobile number."
        }
        if (digits.length < country.minDigits || digits.length > country.maxDigits) {
            return if (country.minDigits == country.maxDigits) {
                "Enter a valid ${country.minDigits}-digit ${country.name} mobile number."
            } else {
                "Enter a valid ${country.minDigits}-${country.maxDigits} digit mobile number."
            }
        }
        return null
    }

    fun formatE164(country: CountryDialCode, rawDigits: String): String {
        val digits = rawDigits.filter { it.isDigit() }
        return "${country.dialCode}$digits"
    }

    fun maskPhoneNumber(e164: String): String {
        if (e164.length <= 6) return e164
        val tail = e164.takeLast(4)
        val prefix = e164.take(3)
        return "$prefix ******$tail"
    }

    fun sendOtpCode(
        context: Context,
        e164PhoneNumber: String,
        forceResendingToken: PhoneAuthProvider.ForceResendingToken?,
        isLinkingMode: Boolean,
        scope: CoroutineScope,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken?) -> Unit,
        onInstantAuthSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findActivity() ?: run {
            onError("Unable to start SMS verification without an Activity context.")
            return
        }

        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            val auth = Firebase.auth
            auth.useAppLanguage()

            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    scope.launch {
                        applyPhoneCredential(
                            credential = credential,
                            isLinkingMode = isLinkingMode,
                            onSuccess = onInstantAuthSuccess,
                            onError = onError
                        )
                    }
                }

                override fun onVerificationFailed(e: FirebaseException) {
                    val errorCode = (e as? FirebaseAuthException)?.errorCode
                    Log.w(TAG, "Phone verification failed: ${e.javaClass.simpleName} code=$errorCode", e)
                    scope.launch(Dispatchers.Main.immediate) {
                        onError(mapVerificationException(e))
                    }
                }

                override fun onCodeSent(
                    verificationId: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    scope.launch(Dispatchers.Main.immediate) {
                        onCodeSent(verificationId, token)
                    }
                }

                override fun onCodeAutoRetrievalTimeOut(verificationId: String) {
                    Log.d(TAG, "SMS auto-retrieval timed out; manual 6-digit OTP entry remains active.")
                }
            }

            val builder = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164PhoneNumber)
                .setTimeout(RESEND_COOLDOWN_SECONDS.toLong(), TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)

            if (forceResendingToken != null) {
                builder.setForceResendingToken(forceResendingToken)
            }

            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate Firebase Phone Auth verification", e)
            onError(mapVerificationException(e))
        }
    }

    fun verifyOtpCode(
        verificationId: String,
        otpCode: String,
        isLinkingMode: Boolean,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanCode = otpCode.filter { it.isDigit() }
        if (cleanCode.length != 6) {
            onError("Enter the 6-digit OTP sent to your mobile number.")
            return
        }
        val credential = PhoneAuthProvider.getCredential(verificationId, cleanCode)
        scope.launch {
            applyPhoneCredential(
                credential = credential,
                isLinkingMode = isLinkingMode,
                onSuccess = onSuccess,
                onError = onError
            )
        }
    }

    private suspend fun applyPhoneCredential(
        credential: PhoneAuthCredential,
        isLinkingMode: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val auth = Firebase.auth
            val currentUser = auth.currentUser
            if (isLinkingMode && currentUser != null) {
                currentUser.linkWithCredential(credential).await()
            } else {
                auth.signInWithCredential(credential).await()
            }
            withContext(Dispatchers.Main.immediate) {
                onSuccess()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            Log.w(TAG, "Phone number already belongs to another account", e)
            withContext(Dispatchers.Main.immediate) {
                onError("This mobile number is already linked to another Lufash AI account. Sign in directly with that mobile number instead.")
            }
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w(TAG, "Invalid or expired OTP credential: code=${e.errorCode}", e)
            val message = if (e.errorCode == "ERROR_SESSION_EXPIRED") {
                "This OTP has expired. Tap Resend OTP to receive a fresh code."
            } else {
                "Invalid or expired 6-digit OTP. Check the code or request a new OTP."
            }
            withContext(Dispatchers.Main.immediate) {
                onError(message)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Phone authentication error", e)
            withContext(Dispatchers.Main.immediate) {
                onError(mapVerificationException(e))
            }
        }
    }

    internal fun mapVerificationException(e: Exception): String {
        val authCode = (e as? FirebaseAuthException)?.errorCode
        return mapVerificationErrorDetails(
            isTooManyRequests = e is FirebaseTooManyRequestsException,
            isNetworkError = e is FirebaseNetworkException,
            isMissingActivityForRecaptcha = e is FirebaseAuthMissingActivityForRecaptchaException,
            isInvalidCredentials = e is FirebaseAuthInvalidCredentialsException,
            errorCode = authCode,
            message = e.message
        )
    }

    internal fun mapVerificationErrorDetails(
        isTooManyRequests: Boolean = false,
        isNetworkError: Boolean = false,
        isMissingActivityForRecaptcha: Boolean = false,
        isInvalidCredentials: Boolean = false,
        errorCode: String? = null,
        message: String? = null
    ): String {
        val msg = message.orEmpty()

        if (isNetworkError || errorCode == "ERROR_NETWORK_REQUEST_FAILED") {
            return "Network error while contacting Firebase Authentication. Check your internet connection and try again."
        }

        if (isMissingActivityForRecaptcha) {
            return "Verification check could not launch reCAPTCHA on this screen. Ensure Chrome or Android System WebView is enabled and try again."
        }

        if (isTooManyRequests ||
            errorCode == "ERROR_TOO_MANY_REQUESTS" ||
            msg.contains("blocked all requests", ignoreCase = true) ||
            msg.contains("unusual activity", ignoreCase = true)
        ) {
            return "Too many OTP requests or unusual activity detected from this device. Please wait before trying again."
        }

        if (errorCode == "ERROR_QUOTA_EXCEEDED" ||
            msg.contains("quota", ignoreCase = true)
        ) {
            return "Firebase SMS quota has been exceeded for this project. Try again later or check your Firebase SMS settings."
        }

        if (msg.contains("region", ignoreCase = true) ||
            msg.contains("SMS unable to be sent", ignoreCase = true)
        ) {
            return "SMS delivery is restricted for this country/region in Firebase Console (Authentication → Settings → SMS region policy)."
        }

        if (errorCode == "ERROR_OPERATION_NOT_ALLOWED" ||
            msg.contains("operation is not allowed", ignoreCase = true) ||
            msg.contains("sign-in provider is disabled", ignoreCase = true) ||
            msg.contains("phone authentication is not enabled", ignoreCase = true) ||
            msg.contains("auth/operation-not-allowed", ignoreCase = true)
        ) {
            return "Firebase Phone Authentication is not enabled yet in Firebase Console. Enable the Phone sign-in provider and Play Integrity/reCAPTCHA to send real SMS OTPs."
        }

        if (errorCode == "ERROR_APP_NOT_AUTHORIZED" ||
            msg.contains("not authorized to use Firebase Authentication", ignoreCase = true) ||
            msg.contains("missing a valid app identifier", ignoreCase = true) ||
            msg.contains("PlayIntegrity", ignoreCase = true) ||
            msg.contains("play integrity", ignoreCase = true)
        ) {
            return "App verification failed (SHA-1/SHA-256 or Play Integrity mismatch). Verify that com.lufash.ai's SHA-1 and SHA-256 fingerprints are added in Firebase Console and Play Integrity API is enabled."
        }

        if (errorCode == "ERROR_CAPTCHA_CHECK_FAILED" ||
            msg.contains("captcha", ignoreCase = true) ||
            msg.contains("reCAPTCHA", ignoreCase = true)
        ) {
            return "reCAPTCHA verification failed or was cancelled. Please try sending the OTP again."
        }

        if (errorCode == "ERROR_SESSION_EXPIRED" ||
            msg.contains("session expired", ignoreCase = true) ||
            msg.contains("code has expired", ignoreCase = true)
        ) {
            return "This OTP has expired. Tap Resend OTP to receive a fresh code."
        }

        if (errorCode == "ERROR_INVALID_VERIFICATION_CODE") {
            return "Invalid 6-digit OTP code. Check the SMS and try again."
        }

        if (errorCode == "ERROR_INVALID_PHONE_NUMBER" || isInvalidCredentials) {
            return "Invalid phone number or verification request. Check the country code and digits and try again."
        }

        return msg.ifBlank {
            "SMS verification failed. Please check your Firebase Phone Auth configuration."
        }
    }
}
