package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.AdminAuthClient
import com.example.data.model.SessionMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminAuthClientTest {

    @Test
    fun `validateAdminInput enforces name, mobile number, and code rules`() {
        assertNotNull(AdminAuthClient.validateAdminInput("", "+919876543210", "123456"))
        assertNotNull(AdminAuthClient.validateAdminInput("A", "+919876543210", "123456"))
        assertNotNull(AdminAuthClient.validateAdminInput("Admin", "123", "123456"))
        assertNotNull(AdminAuthClient.validateAdminInput("Admin", "+919876543210", ""))
        assertNotNull(AdminAuthClient.validateAdminInput("Admin", "+919876543210", "12"))

        assertNull(AdminAuthClient.validateAdminInput("Studio Admin", "+91 98765-43210", "test-code-99"))
    }

    @Test
    fun `normalizeMobileNumber and buildLoginPayloadJson format fields cleanly`() {
        assertEquals("+919876543210", AdminAuthClient.normalizeMobileNumber("+91 (98765) 432-10"))
        assertEquals("9876543210", AdminAuthClient.normalizeMobileNumber("98765 43210"))

        val json = JSONObject(
            AdminAuthClient.buildLoginPayloadJson("  Studio Admin  ", "+91 98765-43210", "  sample-pass  ")
        )
        assertEquals("Studio Admin", json.getString("adminName"))
        assertEquals("+919876543210", json.getString("mobileNumber"))
        assertEquals("sample-pass", json.getString("pin"))
    }

    @Test
    fun `validateBackendUrl rejects blank and non-HTTPS endpoints`() {
        val (blankUrl, blankErr) = AdminAuthClient.validateBackendUrl("")
        assertNull(blankUrl)
        assertNotNull(blankErr)

        val (httpUrl, httpErr) = AdminAuthClient.validateBackendUrl("http://example.com")
        assertNull(httpUrl)
        assertTrue(httpErr.orEmpty().contains("HTTPS"))

        val (httpsUrl, httpsErr) = AdminAuthClient.validateBackendUrl("https://api.lufash.example/")
        assertEquals("https://api.lufash.example", httpsUrl)
        assertNull(httpsErr)
    }

    @Test
    fun `parseError maps invalid credentials, lockout, unconfigured, and revoked session cleanly`() {
        val invalidJson = JSONObject(
            """{"error":{"code":"ADMIN_INVALID_CREDENTIALS","message":"Invalid administrator credentials.","details":{"attemptsRemaining":2}}}"""
        )
        val invalid = AdminAuthClient.parseError(invalidJson, 400)
        assertEquals(2, invalid.attemptsRemaining)
        assertTrue(invalid.message.contains("2 attempt"))

        val lockedJson = JSONObject(
            """{"error":{"code":"ADMIN_LOCKED_OUT","message":"Locked","details":{"retryAfterSeconds":900}}}"""
        )
        val locked = AdminAuthClient.parseError(lockedJson, 429)
        assertEquals(900, locked.retryAfterSeconds)
        assertTrue(locked.message.contains("15 minute"))

        val unconfiguredJson = JSONObject(
            """{"error":{"code":"ADMIN_PIN_NOT_CONFIGURED","message":"Missing env"}}"""
        )
        assertTrue(AdminAuthClient.parseError(unconfiguredJson, 503).message.contains("not configured"))

        val revokedJson = JSONObject(
            """{"error":{"code":"SESSION_REVOKED","message":"Revoked"}}"""
        )
        assertTrue(AdminAuthClient.parseError(revokedJson, 401).message.contains("ended"))
    }

    @Test
    fun `hasAdminRoleClaim grants admin only when server claim role equals owner`() {
        assertTrue(AdminAuthClient.hasAdminRoleClaim(mapOf("role" to "owner")))
        assertFalse(AdminAuthClient.hasAdminRoleClaim(mapOf("role" to "user")))
        assertFalse(AdminAuthClient.hasAdminRoleClaim(emptyMap()))
    }

    @Test
    fun `SessionMode Authenticated defaults to non-admin`() {
        val session = SessionMode.Authenticated(
            uid = "u1",
            displayName = "Normal User",
            email = "user@example.com",
            photoUrl = null
        )
        assertFalse(session.isAdmin)
        assertEquals("", session.adminName)
        assertEquals("", session.authMethod)
    }

    @Test
    fun `AndroidManifest declares only genuine least-privilege permissions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val declared = pkgInfo.requestedPermissions?.toSet().orEmpty()

        assertTrue(declared.contains("android.permission.INTERNET"))
        assertTrue(declared.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertTrue(declared.contains("android.permission.POST_NOTIFICATIONS"))

        val forbiddenOrUnneeded = listOf(
            "android.permission.READ_SMS",
            "android.permission.SEND_SMS",
            "android.permission.READ_CONTACTS",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.CALL_PHONE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_EXTERNAL_STORAGE"
        )
        forbiddenOrUnneeded.forEach { perm ->
            assertFalse("Unexpected permission declared: $perm", declared.contains(perm))
        }
    }
}
