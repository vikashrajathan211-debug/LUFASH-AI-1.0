package com.example

import com.example.data.device.DeviceCompatibilityHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCompatibilityHelperTest {

    @Test
    fun `evaluate accepts 6 GB class RAM on Android 10 or later`() {
        val sixGbRealPhoneBytes = 5_600_000_000L
        val result = DeviceCompatibilityHelper.evaluate(
            totalRamBytes = sixGbRealPhoneBytes,
            androidApiLevel = 29,
            androidReleaseName = "10"
        )
        assertTrue(result.isSupported)
        assertTrue(result.meetsRamRequirement)
        assertTrue(result.meetsOsRequirement)
    }

    @Test
    fun `evaluate rejects devices below 6 GB class RAM or below Android 10`() {
        val fourGbBytes = 4L * 1024 * 1024 * 1024
        val lowRamResult = DeviceCompatibilityHelper.evaluate(
            totalRamBytes = fourGbBytes,
            androidApiLevel = 34,
            androidReleaseName = "14"
        )
        assertFalse(lowRamResult.isSupported)
        assertFalse(lowRamResult.meetsRamRequirement)
        assertTrue(lowRamResult.meetsOsRequirement)

        val oldOsResult = DeviceCompatibilityHelper.evaluate(
            totalRamBytes = 8L * 1024 * 1024 * 1024,
            androidApiLevel = 28,
            androidReleaseName = "9"
        )
        assertFalse(oldOsResult.isSupported)
        assertTrue(oldOsResult.meetsRamRequirement)
        assertFalse(oldOsResult.meetsOsRequirement)
    }
}
