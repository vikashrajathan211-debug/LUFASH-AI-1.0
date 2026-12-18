package com.example

import com.example.ui.permissions.AppPermissionHelper
import com.example.ui.permissions.PermissionAccessState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPermissionHelperTest {

    @Test
    fun `classifyPermissionState distinguishes granted, denied, not requested, and permanently denied`() {
        assertEquals(
            PermissionAccessState.GRANTED,
            AppPermissionHelper.classifyPermissionState(
                isGranted = true,
                shouldShowRationale = false,
                hasRequestedBefore = true
            )
        )
        assertEquals(
            PermissionAccessState.NOT_REQUESTED,
            AppPermissionHelper.classifyPermissionState(
                isGranted = false,
                shouldShowRationale = false,
                hasRequestedBefore = false
            )
        )
        assertEquals(
            PermissionAccessState.DENIED_CAN_ASK,
            AppPermissionHelper.classifyPermissionState(
                isGranted = false,
                shouldShowRationale = true,
                hasRequestedBefore = true
            )
        )
        assertEquals(
            PermissionAccessState.PERMANENTLY_DENIED,
            AppPermissionHelper.classifyPermissionState(
                isGranted = false,
                shouldShowRationale = false,
                hasRequestedBefore = true
            )
        )
    }

    @Test
    fun `API level checks match Android 10 scoped storage and Android 13 notification rules`() {
        assertFalse(AppPermissionHelper.needsPostNotificationsPermission(sdkInt = 32))
        assertTrue(AppPermissionHelper.needsPostNotificationsPermission(sdkInt = 33))
        assertTrue(AppPermissionHelper.needsPostNotificationsPermission(sdkInt = 36))

        assertTrue(AppPermissionHelper.needsLegacyMediaWritePermission(sdkInt = 28))
        assertFalse(AppPermissionHelper.needsLegacyMediaWritePermission(sdkInt = 29))
        assertFalse(AppPermissionHelper.needsLegacyMediaWritePermission(sdkInt = 36))
    }
}
