package com.example

import com.example.data.auth.classifyGoogleCredentialCancellation
import com.example.data.auth.formatFirebaseGoogleAuthError
import com.example.data.auth.isSupportedGoogleIdCredentialType
import com.example.data.auth.shouldForceSignOutOnTokenError
import com.example.data.backend.FileUploadManager
import com.example.ui.components.formatEstimatedMmSs
import com.example.ui.viewmodel.StudioViewModel
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAuthAndStudioUpdatesTest {

    @Test
    fun supportsBothStandardAndSiwgGoogleCredentialTypes() {
        assertTrue(isSupportedGoogleIdCredentialType(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL))
        assertTrue(isSupportedGoogleIdCredentialType(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL))
        assertFalse(isSupportedGoogleIdCredentialType("android.credentials.TYPE_PASSWORD_CREDENTIAL"))
        assertFalse(isSupportedGoogleIdCredentialType(""))
    }

    @Test
    fun classifiesPlayServicesErrorsSeparatelyFromUserCancel() {
        val devConsoleError = classifyGoogleCredentialCancellation(
            errorMessage = "[28444] Developer console is not set up correctly.",
            exceptionMessage = null,
            errorType = "TYPE_GET_CREDENTIAL_CANCELLATION_EXCEPTION"
        )
        assertNotNull(devConsoleError)
        assertTrue(devConsoleError!!.contains("28444"))

        val shaError = classifyGoogleCredentialCancellation(
            errorMessage = "SHA-1 fingerprint mismatch",
            exceptionMessage = null,
            errorType = "CANCEL"
        )
        assertNotNull(shaError)
        assertTrue(shaError!!.contains("SHA-1"))

        val reauthError = classifyGoogleCredentialCancellation(
            errorMessage = "Reauth failed",
            exceptionMessage = null,
            errorType = null
        )
        assertNotNull(reauthError)

        val plainCancel = classifyGoogleCredentialCancellation(
            errorMessage = "activity is cancelled by the user.",
            exceptionMessage = null,
            errorType = "CANCEL"
        )
        assertNull(plainCancel)
        assertNull(classifyGoogleCredentialCancellation(null, null, null))
    }

    @Test
    fun formatsFirebaseGoogleAuthErrorsWithExactCodes() {
        val notAllowed = formatFirebaseGoogleAuthError("ERROR_OPERATION_NOT_ALLOWED", null)
        assertTrue(notAllowed.contains("ERROR_OPERATION_NOT_ALLOWED"))
        assertTrue(notAllowed.contains("not enabled"))

        val appNotAuth = formatFirebaseGoogleAuthError("ERROR_APP_NOT_AUTHORIZED", null)
        assertTrue(appNotAuth.contains("ERROR_APP_NOT_AUTHORIZED"))
        assertTrue(appNotAuth.contains("SHA-1"))

        val invalidCred = formatFirebaseGoogleAuthError("ERROR_INVALID_CREDENTIAL", null)
        assertTrue(invalidCred.contains("ERROR_INVALID_CREDENTIAL"))
    }

    @Test
    fun persistentSessionOnlySignsOutOnExplicitSecurityRevocation() {
        assertTrue(shouldForceSignOutOnTokenError("ERROR_USER_DISABLED"))
        assertTrue(shouldForceSignOutOnTokenError("ERROR_USER_NOT_FOUND"))
        assertTrue(shouldForceSignOutOnTokenError("ERROR_USER_TOKEN_EXPIRED"))
        assertTrue(shouldForceSignOutOnTokenError("ERROR_INVALID_USER_TOKEN"))
        assertTrue(shouldForceSignOutOnTokenError("ERROR_REQUIRES_RECENT_LOGIN"))

        assertFalse(shouldForceSignOutOnTokenError("ERROR_NETWORK_REQUEST_FAILED"))
        assertFalse(shouldForceSignOutOnTokenError("ERROR_TOO_MANY_REQUESTS"))
        assertFalse(shouldForceSignOutOnTokenError(null))
        assertFalse(shouldForceSignOutOnTokenError(""))
    }

    @Test
    fun referenceImageLimitIsStrictlyFiveOnAndroid() {
        assertEquals(5, StudioViewModel.MAX_REFERENCE_IMAGES)
        assertEquals(5, FileUploadManager.MAX_REFERENCE_IMAGES)
        assertTrue(FileUploadManager.ALLOWED_MIME_TYPES.contains("image/jpeg"))
        assertTrue(FileUploadManager.ALLOWED_MIME_TYPES.contains("image/jpg"))
        assertTrue(FileUploadManager.ALLOWED_MIME_TYPES.contains("image/png"))
        assertTrue(FileUploadManager.ALLOWED_MIME_TYPES.contains("image/webp"))
    }

    @Test
    fun formatsEstimatedRemainingSecondsAsMmSs() {
        assertEquals("02:35", formatEstimatedMmSs(155))
        assertEquals("00:00", formatEstimatedMmSs(0))
        assertEquals("00:00", formatEstimatedMmSs(-12))
        assertEquals("01:05", formatEstimatedMmSs(65))
        assertEquals("10:00", formatEstimatedMmSs(600))
    }
}
