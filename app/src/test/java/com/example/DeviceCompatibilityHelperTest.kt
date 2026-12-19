package com.example

import com.example.data.device.DeviceCompatibilityHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCompatibilityHelperTest {

    @Test
    fun `evaluate accepts any RAM size on Android 10 or later`() {
        val twoGbBytes = 2L * 1024 * 1024 * 1024
        val lowRamResult = DeviceCompatibilityHelper.evaluate(
            totalRamBytes = twoGbBytes,
            androidApiLevel = 29,
            androidReleaseName = "10"
        )
        assertTrue(lowRamResult.isSupported)
        assertTrue(lowRamResult.meetsRamRequirement)
        assertTrue(lowRamResult.meetsOsRequirement)

        val fourGbBytes = 4L * 1024 * 1024 * 1024
        val midRamResult = DeviceCompatibilityHelper.evaluate(
            totalRamBytes = fourGbBytes,
            androidApiLevel = 34,
            androidReleaseName = "14"
        )
        assertTrue(midRamResult.isSupported)
        assertTrue(midRamResult.meetsRamRequirement)
        assertTrue(midRamResult.meetsOsRequirement)
    }

    @Test
    fun `evaluate reports unsupported OS below Android 10 regardless of RAM`() {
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
