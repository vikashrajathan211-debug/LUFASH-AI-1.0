package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.device.CameraCapabilitySummary
import com.example.data.device.CompatibilityStatus
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.device.DeviceHardwareSnapshot
import com.example.data.device.NetworkStatusSummary
import com.example.data.device.PermissionStatusItem
import com.example.data.device.ScreenSizeClass
import com.example.data.device.VideoCodecSupport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceCompatibilityScannerTest {

    private fun baseSnapshot(
        androidApiLevel: Int = 35,
        androidRelease: String = "15",
        screenWidthPx: Int = 1080,
        screenHeightPx: Int = 2400,
        density: Float = 2.75f,
        isLandscape: Boolean = false,
        totalRamBytes: Long = 8L * GB,
        availableRamBytes: Long = 4L * GB,
        lowMemoryReported: Boolean = false,
        isLowRamDevice: Boolean = false,
        totalStorageBytes: Long = 128L * GB,
        availableStorageBytes: Long = 32L * GB,
        glEsMajor: Int = 3,
        glEsMinor: Int = 2,
        hardwareAccelerationSupported: Boolean = true,
        codecs: List<VideoCodecSupport> = listOf(
            VideoCodecSupport("H.264 / AVC", "video/avc", true, true, true, true, false),
            VideoCodecSupport("H.265 / HEVC", "video/hevc", true, true, true, true, true)
        ),
        networkConnected: Boolean = true,
        animatorDurationScale: Float = 1f
    ) = DeviceHardwareSnapshot(
        manufacturer = "Samsung",
        model = "SM-S928B",
        androidRelease = androidRelease,
        androidApiLevel = androidApiLevel,
        screenWidthPx = screenWidthPx,
        screenHeightPx = screenHeightPx,
        densityDpi = 440,
        density = density,
        isLandscape = isLandscape,
        totalRamBytes = totalRamBytes,
        availableRamBytes = availableRamBytes,
        lowMemoryReported = lowMemoryReported,
        isLowRamDevice = isLowRamDevice,
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        totalStorageBytes = totalStorageBytes,
        availableStorageBytes = availableStorageBytes,
        glEsVersionMajor = glEsMajor,
        glEsVersionMinor = glEsMinor,
        glEsVersionLabel = "$glEsMajor.$glEsMinor",
        hasVulkanSupport = true,
        hardwareAccelerationSupported = hardwareAccelerationSupported,
        cameraCapabilities = CameraCapabilitySummary(true, true, true, true),
        networkStatus = NetworkStatusSummary(networkConnected, networkConnected, if (networkConnected) "Wi-Fi" else "Offline"),
        permissions = listOf(
            PermissionStatusItem("Photo & Video Picker", "Zero-Permission", true, "Android Photo Picker")
        ),
        codecs = codecs,
        animatorDurationScale = animatorDurationScale
    )

    @Test
    fun `healthy modern device reports Compatible across all sections`() {
        val report = DeviceCompatibilityScanner.evaluateReport(baseSnapshot())
        assertEquals(CompatibilityStatus.COMPATIBLE, report.overallCompatibility.status)
        assertEquals(CompatibilityStatus.COMPATIBLE, report.androidCompatibility.status)
        assertEquals(CompatibilityStatus.COMPATIBLE, report.screenCompatibility.status)
        assertEquals(CompatibilityStatus.COMPATIBLE, report.memoryStatus.status)
        assertEquals(CompatibilityStatus.COMPATIBLE, report.graphicsCompatibility.status)
        assertEquals(CompatibilityStatus.COMPATIBLE, report.videoPlaybackCompatibility.status)
        assertEquals(CompatibilityStatus.COMPATIBLE, report.storageStatus.status)
        assertFalse(report.shouldOptimizeAnimations)
        assertEquals(8, report.allSections.size)
    }

    @Test
    fun `low available memory enables animation optimization and Limited Support`() {
        val report = DeviceCompatibilityScanner.evaluateReport(
            baseSnapshot(availableRamBytes = 300L * MB, totalRamBytes = 4L * GB)
        )
        assertEquals(CompatibilityStatus.LIMITED, report.memoryStatus.status)
        assertEquals(CompatibilityStatus.LIMITED, report.overallCompatibility.status)
        assertTrue(report.shouldOptimizeAnimations)
        assertTrue(report.adaptationsApplied.any { it.contains("animation", ignoreCase = true) })
    }

    @Test
    fun `low free storage marks storage Unsupported and overall Limited Support`() {
        val report = DeviceCompatibilityScanner.evaluateReport(
            baseSnapshot(availableStorageBytes = 80L * MB)
        )
        assertEquals(CompatibilityStatus.UNSUPPORTED, report.storageStatus.status)
        assertEquals(CompatibilityStatus.LIMITED, report.overallCompatibility.status)
        assertTrue(report.limitations.any { it.contains("storage", ignoreCase = true) })
    }

    @Test
    fun `android API below 24 reports Unsupported overall`() {
        val report = DeviceCompatibilityScanner.evaluateReport(
            baseSnapshot(androidApiLevel = 23, androidRelease = "6.0")
        )
        assertEquals(CompatibilityStatus.UNSUPPORTED, report.androidCompatibility.status)
        assertEquals(CompatibilityStatus.UNSUPPORTED, report.overallCompatibility.status)
    }

    @Test
    fun `missing H264 and HEVC decoders report video playback Unsupported`() {
        val report = DeviceCompatibilityScanner.evaluateReport(
            baseSnapshot(
                codecs = listOf(
                    VideoCodecSupport("H.264 / AVC", "video/avc", false, false, false, false, false),
                    VideoCodecSupport("H.265 / HEVC", "video/hevc", false, false, false, false, false)
                )
            )
        )
        assertEquals(CompatibilityStatus.UNSUPPORTED, report.videoPlaybackCompatibility.status)
        assertEquals(CompatibilityStatus.UNSUPPORTED, report.overallCompatibility.status)
    }

    @Test
    fun `720p only video decoding reports Limited Support without changing settings`() {
        val report = DeviceCompatibilityScanner.evaluateReport(
            baseSnapshot(
                codecs = listOf(
                    VideoCodecSupport("H.264 / AVC", "video/avc", true, true, true, false, false)
                )
            )
        )
        assertEquals(CompatibilityStatus.LIMITED, report.videoPlaybackCompatibility.status)
        assertEquals(CompatibilityStatus.LIMITED, report.overallCompatibility.status)
    }

    @Test
    fun `screen size classifier distinguishes small medium and large screens`() {
        assertEquals(ScreenSizeClass.SMALL, DeviceCompatibilityScanner.classifyScreenSize(320))
        assertEquals(ScreenSizeClass.MEDIUM, DeviceCompatibilityScanner.classifyScreenSize(412))
        assertEquals(ScreenSizeClass.LARGE, DeviceCompatibilityScanner.classifyScreenSize(720))
    }

    @Test
    fun `scanDevice executes safely on Android context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = DeviceCompatibilityScanner.scanDevice(context)
        assertEquals(8, report.allSections.size)
        assertTrue(report.deviceDetected.summary.isNotBlank())
        assertTrue(report.snapshot.permissions.any { it.name.contains("Photo") })
    }

    @Test
    fun `google-services json contains package name com lufash ai`() {
        val candidateFiles = listOf(
            File("google-services.json"),
            File("app/google-services.json")
        )
        val configFile = candidateFiles.firstOrNull { it.exists() }
        assertTrue("Expected google-services.json to exist", configFile != null)
        val root = Json.parseToJsonElement(configFile!!.readText()).jsonObject
        val clients = root["client"]!!.jsonArray
        val packages = clients.mapNotNull { entry ->
            entry.jsonObject["client_info"]
                ?.jsonObject?.get("android_client_info")
                ?.jsonObject?.get("package_name")
                ?.jsonPrimitive?.content
        }
        assertTrue(
            "Expected com.lufash.ai in google-services.json clients, found: $packages",
            packages.contains("com.lufash.ai")
        )
    }

    companion object {
        private const val MB = 1024L * 1024L
        private const val GB = 1024L * MB
    }
}
