package com.example

import com.example.data.auth.PhoneAuthHelper
import com.example.data.auth.SUPPORTED_COUNTRY_CODES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAuthHelperTest {

    @Test
    fun `validatePhoneNumber accepts valid 10-digit India mobile number`() {
        val india = SUPPORTED_COUNTRY_CODES.first { it.isoCode == "IN" }
        assertNull(PhoneAuthHelper.validatePhoneNumber(india, "9876543210"))
        assertEquals("+919876543210", PhoneAuthHelper.formatE164(india, "98765-43210"))
        assertEquals("+91 ******3210", PhoneAuthHelper.maskPhoneNumber("+919876543210"))
    }

    @Test
    fun `validatePhoneNumber rejects blank or wrong-length digits`() {
        val us = SUPPORTED_COUNTRY_CODES.first { it.isoCode == "US" }
        assertEquals("Enter your mobile number.", PhoneAuthHelper.validatePhoneNumber(us, "   "))
        assertEquals(
            "Enter a valid 10-digit United States mobile number.",
            PhoneAuthHelper.validatePhoneNumber(us, "12345")
        )
    }

    @Test
    fun `mapVerificationErrorDetails separates blocked requests from disabled Phone Auth`() {
        val disabledMsg = PhoneAuthHelper.mapVerificationErrorDetails(
            errorCode = "ERROR_OPERATION_NOT_ALLOWED",
            message = "This operation is not allowed. You must enable this service in the console."
        )
        assertTrue(disabledMsg.contains("not enabled yet in Firebase Console"))

        val blockedMsg = PhoneAuthHelper.mapVerificationErrorDetails(
            isTooManyRequests = true,
            message = "We have blocked all requests from this device due to unusual activity. Try again later."
        )
        assertTrue(blockedMsg.contains("Too many OTP requests"))
        assertTrue(!blockedMsg.contains("not enabled yet"))
    }

    @Test
    fun `mapVerificationErrorDetails maps Play Integrity, region restriction, reCAPTCHA, and session expiry`() {
        val shaMismatchMsg = PhoneAuthHelper.mapVerificationErrorDetails(
            errorCode = "ERROR_APP_NOT_AUTHORIZED",
            message = "This app is not authorized to use Firebase Authentication. Please verify package name, SHA-1, and SHA-256."
        )
        assertTrue(shaMismatchMsg.contains("SHA-1 and SHA-256"))

        val regionMsg = PhoneAuthHelper.mapVerificationErrorDetails(
            message = "SMS unable to be sent until this region enabled by the app developer."
        )
        assertTrue(regionMsg.contains("SMS region policy"))

        val missingActivityMsg = PhoneAuthHelper.mapVerificationErrorDetails(
            isMissingActivityForRecaptcha = true,
            message = "Missing Activity"
        )
        assertTrue(missingActivityMsg.contains("reCAPTCHA"))

        val expiredMsg = PhoneAuthHelper.mapVerificationErrorDetails(
            errorCode = "ERROR_SESSION_EXPIRED",
            message = "The sms code has expired."
        )
        assertTrue(expiredMsg.contains("expired"))
    }
}
