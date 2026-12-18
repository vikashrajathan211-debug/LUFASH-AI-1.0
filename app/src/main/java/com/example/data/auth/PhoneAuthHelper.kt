package com.example.data.auth

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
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
                Log.w(TAG, "Phone verification failed: ${e.javaClass.simpleName}", e)
                onError(mapVerificationException(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId, token)
            }
        }

        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(e164PhoneNumber)
            .setTimeout(RESEND_COOLDOWN_SECONDS.toLong(), TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (forceResendingToken != null) {
            builder.setForceResendingToken(forceResendingToken)
        }

        PhoneAuthProvider.verifyPhoneNumber(builder.build())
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
            val currentUser = Firebase.auth.currentUser
            if (isLinkingMode && currentUser != null) {
                currentUser.linkWithCredential(credential).await()
            } else {
                Firebase.auth.signInWithCredential(credential).await()
            }
            onSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            Log.w(TAG, "Phone number already belongs to another account", e)
            onError("This mobile number is already linked to another Lufash AI account. Sign in directly with that mobile number instead.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w(TAG, "Invalid or expired OTP code", e)
            onError("Invalid or expired 6-digit OTP. Check the code or request a new OTP.")
        } catch (e: Exception) {
            Log.e(TAG, "Phone authentication error", e)
            onError(mapVerificationException(e))
        }
    }

    private fun mapVerificationException(e: Exception): String {
        if (e is FirebaseTooManyRequestsException) {
            return "Too many OTP requests were sent from this device. Please wait before trying again."
        }
        if (e is FirebaseAuthInvalidCredentialsException) {
            return "Invalid phone number or verification request. Check the number and try again."
        }
        if (e is FirebaseAuthException) {
            val code = e.errorCode
            val msg = e.message.orEmpty()
            if (code == "ERROR_OPERATION_NOT_ALLOWED" ||
                msg.contains("not enabled", ignoreCase = true) ||
                msg.contains("blocked", ignoreCase = true)
            ) {
                return "Firebase Phone Authentication is not enabled yet in Firebase Console. Enable the Phone sign-in provider and Play Integrity/reCAPTCHA to send real SMS OTPs."
            }
            if (code == "ERROR_SESSION_EXPIRED") {
                return "This OTP has expired. Tap Resend OTP to receive a fresh code."
            }
        }
        return e.localizedMessage ?: "SMS verification failed. Please check your Firebase Phone Auth configuration."
    }
}
