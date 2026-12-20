package com.example.data.device

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Overall or per-category device compatibility status labels.
 */
enum class CompatibilityStatus(val label: String) {
    COMPATIBLE("Compatible"),
    LIMITED("Limited Support"),
    UNSUPPORTED("Unsupported")
}

enum class ScreenSizeClass(val label: String) {
    SMALL("Compact / Small"),
    MEDIUM("Standard / Medium"),
    LARGE("Large / Tablet")
}

data class VideoCodecSupport(
    val label: String,
    val mimeType: String,
    val isSupported: Boolean,
    val isHardwareAccelerated: Boolean,
    val supports720p: Boolean,
    val supports1080p: Boolean,
    val supports4k: Boolean
)

data class CameraCapabilitySummary(
    val hasAnyCamera: Boolean,
    val hasFrontCamera: Boolean,
    val hasFlash: Boolean,
    val hasAutoFocus: Boolean
)

data class NetworkStatusSummary(
    val isConnected: Boolean,
    val hasValidatedInternet: Boolean,
    val transportLabel: String
)

data class PermissionStatusItem(
    val name: String,
    val statusLabel: String,
    val isGranted: Boolean,
    val note: String
)

data class CompatibilitySectionResult(
    val title: String,
    val status: CompatibilityStatus,
    val summary: String,
    val detail: String
)

/**
 * Non-sensitive, local-only hardware & capability snapshot.
 * Intentionally excludes IMEI, contacts, messages, call logs, passwords,
 * personal files, Android ID, MAC address, and serial numbers.
 */
data class DeviceHardwareSnapshot(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val androidApiLevel: Int,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val densityDpi: Int,
    val density: Float,
    val isLandscape: Boolean,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val lowMemoryReported: Boolean,
    val isLowRamDevice: Boolean,
    val supportedAbis: List<String>,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long,
    val glEsVersionMajor: Int,
    val glEsVersionMinor: Int,
    val glEsVersionLabel: String,
    val hasVulkanSupport: Boolean,
    val hardwareAccelerationSupported: Boolean,
    val cameraCapabilities: CameraCapabilitySummary,
    val networkStatus: NetworkStatusSummary,
    val permissions: List<PermissionStatusItem>,
    val codecs: List<VideoCodecSupport>,
    val animatorDurationScale: Float = 1f,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

data class DeviceCompatibilityReport(
    val snapshot: DeviceHardwareSnapshot,
    val screenSizeClass: ScreenSizeClass,
    val deviceDetected: CompatibilitySectionResult,
    val androidCompatibility: CompatibilitySectionResult,
    val screenCompatibility: CompatibilitySectionResult,
    val memoryStatus: CompatibilitySectionResult,
    val graphicsCompatibility: CompatibilitySectionResult,
    val videoPlaybackCompatibility: CompatibilitySectionResult,
    val storageStatus: CompatibilitySectionResult,
    val overallCompatibility: CompatibilitySectionResult,
    val limitations: List<String>,
    val adaptationsApplied: List<String>,
    val shouldOptimizeAnimations: Boolean
) {
    val allSections: List<CompatibilitySectionResult>
        get() = listOf(
            deviceDetected,
            androidCompatibility,
            screenCompatibility,
            memoryStatus,
            graphicsCompatibility,
            videoPlaybackCompatibility,
            storageStatus,
            overallCompatibility
        )
}

object DeviceCompatibilityScanner {
    const val MIN_SUPPORTED_API_LEVEL: Int = Build.VERSION_CODES.N // API 24 (app minSdk)
    const val RECOMMENDED_API_LEVEL: Int = Build.VERSION_CODES.Q // API 29 (Android 10)
    const val LOW_AVAILABLE_RAM_BYTES: Long = 512L * 1024L * 1024L // 512 MB
    const val LIMITED_TOTAL_RAM_BYTES: Long = 3L * 1024L * 1024L * 1024L // 3 GB
    const val MIN_FREE_STORAGE_BYTES: Long = 150L * 1024L * 1024L // 150 MB
    const val RECOMMENDED_FREE_STORAGE_BYTES: Long = 500L * 1024L * 1024L // 500 MB
    const val EXPORT_SAFETY_BUFFER_BYTES: Long = 50L * 1024L * 1024L // 50 MB

    private val TRACKED_CODECS = listOf(
        "H.264 / AVC" to "video/avc",
        "H.265 / HEVC" to "video/hevc",
        "VP9" to "video/x-vnd.on2.vp9",
        "AV1" to "video/av01"
    )

    fun scanDevice(context: Context): DeviceCompatibilityReport {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memoryInfo)

        val metrics = appContext.resources.displayMetrics
        val isLandscape = appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val (totalStorage, availableStorage) = readInternalStorageBytes(appContext)
        val (glMajor, glMinor, glLabel) = readGlEsVersion(am)
        val pm = appContext.packageManager

        val hasVulkan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        } else {
            false
        }

        val hardwareAccelSupported = glMajor >= 2 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N

        val cameraCaps = CameraCapabilitySummary(
            hasAnyCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
            hasFrontCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT),
            hasFlash = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH),
            hasAutoFocus = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_AUTOFOCUS)
        )

        val networkStatus = readNetworkStatus(appContext)
        val permissions = readPermissionStatuses(appContext)
        val codecs = detectVideoCodecs()

        val animatorScale = try {
            Settings.Global.getFloat(
                appContext.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        } catch (_: Exception) {
            1f
        }

        val manufacturer = Build.MANUFACTURER.orEmpty()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            .ifBlank { "Android" }
        val model = Build.MODEL.orEmpty().ifBlank { "Device" }

        val snapshot = DeviceHardwareSnapshot(
            manufacturer = manufacturer,
            model = model,
            androidRelease = Build.VERSION.RELEASE.orEmpty().ifBlank { Build.VERSION.SDK_INT.toString() },
            androidApiLevel = Build.VERSION.SDK_INT,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            density = metrics.density.coerceAtLeast(0.5f),
            isLandscape = isLandscape,
            totalRamBytes = memoryInfo.totalMem.coerceAtLeast(0L),
            availableRamBytes = memoryInfo.availMem.coerceAtLeast(0L),
            lowMemoryReported = memoryInfo.lowMemory,
            isLowRamDevice = am?.isLowRamDevice == true,
            supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
            totalStorageBytes = totalStorage,
            availableStorageBytes = availableStorage,
            glEsVersionMajor = glMajor,
            glEsVersionMinor = glMinor,
            glEsVersionLabel = glLabel,
            hasVulkanSupport = hasVulkan,
            hardwareAccelerationSupported = hardwareAccelSupported,
            cameraCapabilities = cameraCaps,
            networkStatus = networkStatus,
            permissions = permissions,
            codecs = codecs,
            animatorDurationScale = animatorScale,
            scannedAtMillis = System.currentTimeMillis()
        )
        return evaluateReport(snapshot)
    }

    fun evaluateReport(snapshot: DeviceHardwareSnapshot): DeviceCompatibilityReport {
        val limitations = mutableListOf<String>()
        val adaptations = mutableListOf<String>()

        // 1. Device Detected
        val primaryAbi = snapshot.supportedAbis.firstOrNull() ?: "Unknown ABI"
        val is64Bit = snapshot.supportedAbis.any { it.contains("64") }
        val deviceSection = CompatibilitySectionResult(
            title = "Device Detected",
            status = CompatibilityStatus.COMPATIBLE,
            summary = "${snapshot.manufacturer} ${snapshot.model}".trim(),
            detail = "CPU ABI: $primaryAbi (${if (is64Bit) "64-bit" else "32-bit"}) · All ABIs: ${
                snapshot.supportedAbis.joinToString(", ").ifBlank { "Unavailable" }
            }"
        )

        // 2. Android Compatibility
        val androidSection = when {
            snapshot.androidApiLevel < MIN_SUPPORTED_API_LEVEL -> {
                limitations.add("Android API ${snapshot.androidApiLevel} is below the minimum supported API $MIN_SUPPORTED_API_LEVEL.")
                CompatibilitySectionResult(
                    title = "Android Compatibility",
                    status = CompatibilityStatus.UNSUPPORTED,
                    summary = "Android ${snapshot.androidRelease} (API ${snapshot.androidApiLevel})",
                    detail = "Requires Android 7.0 (API $MIN_SUPPORTED_API_LEVEL) or newer."
                )
            }
            snapshot.androidApiLevel < RECOMMENDED_API_LEVEL -> {
                limitations.add("Android ${snapshot.androidRelease} (API ${snapshot.androidApiLevel}) uses legacy compatibility mode; Android 10+ (API 29) is recommended.")
                adaptations.add("Legacy MediaStore export path enabled when saving videos on Android 9 or older.")
                CompatibilitySectionResult(
                    title = "Android Compatibility",
                    status = CompatibilityStatus.LIMITED,
                    summary = "Android ${snapshot.androidRelease} (API ${snapshot.androidApiLevel})",
                    detail = "Runs with legacy support. Android 10 (API 29)+ is recommended for best media and security support."
                )
            }
            else -> CompatibilitySectionResult(
                title = "Android Compatibility",
                status = CompatibilityStatus.COMPATIBLE,
                summary = "Android ${snapshot.androidRelease} (API ${snapshot.androidApiLevel})",
                detail = "Meets recommended Android 10+ (API $RECOMMENDED_API_LEVEL+) requirements."
            )
        }

        // 3. Screen Compatibility
        val safeDensity = snapshot.density.coerceAtLeast(0.5f)
        val widthDp = (snapshot.screenWidthPx / safeDensity).toInt()
        val heightDp = (snapshot.screenHeightPx / safeDensity).toInt()
        val shortestWidthDp = minOf(widthDp, heightDp)
        val screenClass = classifyScreenSize(shortestWidthDp)
        val orientationLabel = if (snapshot.isLandscape) "Landscape" else "Portrait"

        val screenSection = when {
            snapshot.screenWidthPx <= 0 || snapshot.screenHeightPx <= 0 -> CompatibilitySectionResult(
                title = "Screen Compatibility",
                status = CompatibilityStatus.LIMITED,
                summary = "Display metrics unavailable",
                detail = "Responsive layout defaults active."
            )
            shortestWidthDp < 320 -> {
                limitations.add("Very compact screen width (${shortestWidthDp}dp); tighter card spacing may apply.")
                adaptations.add("Compact responsive spacing enabled to avoid text or button clipping.")
                CompatibilitySectionResult(
                    title = "Screen Compatibility",
                    status = CompatibilityStatus.LIMITED,
                    summary = "${snapshot.screenWidthPx}×${snapshot.screenHeightPx} px · ${screenClass.label}",
                    detail = "${widthDp}×${heightDp} dp · ${snapshot.densityDpi} dpi · $orientationLabel"
                )
            }
            else -> CompatibilitySectionResult(
                title = "Screen Compatibility",
                status = CompatibilityStatus.COMPATIBLE,
                summary = "${snapshot.screenWidthPx}×${snapshot.screenHeightPx} px · ${screenClass.label}",
                detail = "${widthDp}×${heightDp} dp · ${snapshot.densityDpi} dpi · $orientationLabel"
            )
        }

        // 4. Memory Status
        val hasRealRamInfo = snapshot.totalRamBytes > 0L
        val tightAvailableRam = hasRealRamInfo &&
            snapshot.availableRamBytes in 1L..LOW_AVAILABLE_RAM_BYTES
        val lowTotalRam = hasRealRamInfo && snapshot.totalRamBytes < LIMITED_TOTAL_RAM_BYTES
        val shouldOptimizeAnimations = snapshot.isLowRamDevice ||
            snapshot.animatorDurationScale == 0f ||
            (hasRealRamInfo && (snapshot.lowMemoryReported || tightAvailableRam))

        val memorySection = when {
            !hasRealRamInfo -> CompatibilitySectionResult(
                title = "Memory Status",
                status = CompatibilityStatus.LIMITED,
                summary = "Memory info unavailable",
                detail = "Standard lightweight rendering safety preserved."
            )
            snapshot.isLowRamDevice || snapshot.lowMemoryReported || tightAvailableRam -> {
                limitations.add("Low available memory detected (${formatBytes(snapshot.availableRamBytes)} free of ${formatBytes(snapshot.totalRamBytes)}).")
                adaptations.add("Reduced heavy blur/liquid animation effects for smoother performance.")
                CompatibilitySectionResult(
                    title = "Memory Status",
                    status = CompatibilityStatus.LIMITED,
                    summary = "${formatBytes(snapshot.availableRamBytes)} free of ${formatBytes(snapshot.totalRamBytes)}",
                    detail = "Low-memory optimization active. Cloud video generation is unaffected."
                )
            }
            lowTotalRam -> {
                adaptations.add("Keep background apps minimal while previewing HD videos.")
                CompatibilitySectionResult(
                    title = "Memory Status",
                    status = CompatibilityStatus.LIMITED,
                    summary = "${formatBytes(snapshot.availableRamBytes)} free of ${formatBytes(snapshot.totalRamBytes)}",
                    detail = "Under 3 GB total RAM detected; optimized previews keep playback smooth."
                )
            }
            else -> CompatibilitySectionResult(
                title = "Memory Status",
                status = CompatibilityStatus.COMPATIBLE,
                summary = "${formatBytes(snapshot.availableRamBytes)} free of ${formatBytes(snapshot.totalRamBytes)}",
                detail = "Healthy memory headroom for white liquid-glass UI and HD video playback."
            )
        }

        if (snapshot.animatorDurationScale == 0f && !adaptations.any { it.contains("animation", ignoreCase = true) }) {
            adaptations.add("System reduced-motion setting respected; decorative animations simplified.")
        }

        // 5. Graphics Compatibility
        val graphicsSection = when {
            snapshot.glEsVersionMajor in 1 until 2 -> {
                limitations.add("OpenGL ES ${snapshot.glEsVersionLabel} is below OpenGL ES 2.0.")
                CompatibilitySectionResult(
                    title = "Graphics Compatibility",
                    status = CompatibilityStatus.UNSUPPORTED,
                    summary = "OpenGL ES ${snapshot.glEsVersionLabel}",
                    detail = "Hardware accelerated UI and ExoPlayer video surfaces require OpenGL ES 2.0+."
                )
            }
            !snapshot.hardwareAccelerationSupported -> {
                limitations.add("Hardware graphics acceleration status could not be confirmed.")
                adaptations.add("Lightweight fallback card rendering applied where needed.")
                CompatibilitySectionResult(
                    title = "Graphics Compatibility",
                    status = CompatibilityStatus.LIMITED,
                    summary = "OpenGL ES ${snapshot.glEsVersionLabel}",
                    detail = "Vulkan: ${if (snapshot.hasVulkanSupport) "Available" else "Not reported"} · Limited acceleration info."
                )
            }
            snapshot.glEsVersionMajor == 2 -> {
                adaptations.add("Using standard OpenGL ES 2.0 rendering path.")
                CompatibilitySectionResult(
                    title = "Graphics Compatibility",
                    status = CompatibilityStatus.COMPATIBLE,
                    summary = "OpenGL ES ${snapshot.glEsVersionLabel} · HW Accel Ready",
                    detail = "Vulkan: ${if (snapshot.hasVulkanSupport) "Available" else "Not reported"} · Smooth 2D/video compositing supported."
                )
            }
            else -> CompatibilitySectionResult(
                title = "Graphics Compatibility",
                status = CompatibilityStatus.COMPATIBLE,
                summary = "OpenGL ES ${snapshot.glEsVersionLabel} · HW Accel Ready",
                detail = "Vulkan: ${if (snapshot.hasVulkanSupport) "Available" else "Not reported"} · Full liquid-glass acceleration supported."
            )
        }

        // 6. Video Playback Compatibility
        val avc = snapshot.codecs.firstOrNull { it.mimeType == "video/avc" }
        val hevc = snapshot.codecs.firstOrNull { it.mimeType == "video/hevc" }
        val anyCodec = snapshot.codecs.any { it.isSupported }
        val supports720p = snapshot.codecs.any { it.isSupported && it.supports720p }
        val supports1080p = snapshot.codecs.any { it.isSupported && it.supports1080p }

        val videoSection = when {
            snapshot.codecs.isEmpty() -> CompatibilitySectionResult(
                title = "Video Playback Compatibility",
                status = CompatibilityStatus.LIMITED,
                summary = "Codec scan unavailable",
                detail = "ExoPlayer will handle format fallback automatically during playback."
            )
            !anyCodec || (avc != null && !avc.isSupported && hevc?.isSupported != true) -> {
                limitations.add("No compatible H.264/AVC or H.265/HEVC decoder detected on this device.")
                CompatibilitySectionResult(
                    title = "Video Playback Compatibility",
                    status = CompatibilityStatus.UNSUPPORTED,
                    summary = "Missing H.264 / HEVC decoder",
                    detail = "MP4 playback may fail on this device. Cloud video generation still runs on the backend."
                )
            }
            !supports1080p -> {
                limitations.add(
                    if (supports720p) {
                        "720p playback is supported; 1080p hardware/software decoding is not confirmed."
                    } else {
                        "Standard MP4 decoder detected, but HD resolution smoothness is not confirmed."
                    }
                )
                CompatibilitySectionResult(
                    title = "Video Playback Compatibility",
                    status = CompatibilityStatus.LIMITED,
                    summary = if (supports720p) "Smooth 720p · Limited 1080p" else "Basic codec support",
                    detail = "${snapshot.codecs.count { it.isSupported }}/${snapshot.codecs.size} tracked codecs available. User resolution choices are never changed automatically."
                )
            }
            else -> CompatibilitySectionResult(
                title = "Video Playback Compatibility",
                status = CompatibilityStatus.COMPATIBLE,
                summary = "720p & 1080p Ready",
                detail = "${snapshot.codecs.count { it.isSupported }}/${snapshot.codecs.size} tracked codecs available (${
                    snapshot.codecs.filter { it.isSupported }.joinToString(", ") { it.label.substringBefore(" ") }
                })."
            )
        }

        // 7. Storage Status
        val hasStorageInfo = snapshot.totalStorageBytes > 0L
        val storageSection = when {
            !hasStorageInfo -> CompatibilitySectionResult(
                title = "Storage Status",
                status = CompatibilityStatus.LIMITED,
                summary = "Storage metrics unavailable",
                detail = "Ensure sufficient free space before exporting MP4 videos."
            )
            snapshot.availableStorageBytes < MIN_FREE_STORAGE_BYTES -> {
                limitations.add("Very low free storage (${formatBytes(snapshot.availableStorageBytes)} left). Video downloads/exports may fail.")
                adaptations.add("Downloads check free space before saving to avoid incomplete MP4 exports.")
                CompatibilitySectionResult(
                    title = "Storage Status",
                    status = CompatibilityStatus.UNSUPPORTED,
                    summary = "${formatBytes(snapshot.availableStorageBytes)} free of ${formatBytes(snapshot.totalStorageBytes)}",
                    detail = "At least ${formatBytes(MIN_FREE_STORAGE_BYTES)} free space is recommended before saving videos."
                )
            }
            snapshot.availableStorageBytes < RECOMMENDED_FREE_STORAGE_BYTES -> {
                limitations.add("Moderate free storage (${formatBytes(snapshot.availableStorageBytes)} left). Free up space for large exports.")
                adaptations.add("Pre-export storage check active before writing MP4 files to gallery.")
                CompatibilitySectionResult(
                    title = "Storage Status",
                    status = CompatibilityStatus.LIMITED,
                    summary = "${formatBytes(snapshot.availableStorageBytes)} free of ${formatBytes(snapshot.totalStorageBytes)}",
                    detail = "Usable, though 500 MB+ free space is recommended for comfortable video caching."
                )
            }
            else -> CompatibilitySectionResult(
                title = "Storage Status",
                status = CompatibilityStatus.COMPATIBLE,
                summary = "${formatBytes(snapshot.availableStorageBytes)} free of ${formatBytes(snapshot.totalStorageBytes)}",
                detail = "Plenty of space for caching and exporting generated MP4 videos."
            )
        }

        if (!snapshot.networkStatus.isConnected) {
            limitations.add("No active network connection. Cloud login and video generation require internet access.")
        }

        // 8. Overall Compatibility Result
        val evaluatedStatuses = listOf(
            androidSection.status,
            screenSection.status,
            memorySection.status,
            graphicsSection.status,
            videoSection.status,
            storageSection.status
        )
        val coreUnsupported = androidSection.status == CompatibilityStatus.UNSUPPORTED ||
            graphicsSection.status == CompatibilityStatus.UNSUPPORTED ||
            videoSection.status == CompatibilityStatus.UNSUPPORTED

        val overallStatus = when {
            coreUnsupported -> CompatibilityStatus.UNSUPPORTED
            evaluatedStatuses.any { it == CompatibilityStatus.LIMITED || it == CompatibilityStatus.UNSUPPORTED } ->
                CompatibilityStatus.LIMITED
            else -> CompatibilityStatus.COMPATIBLE
        }

        val overallSummary = when (overallStatus) {
            CompatibilityStatus.COMPATIBLE -> "Ready for Lufash AI Studio"
            CompatibilityStatus.LIMITED -> "Runs with smart mobile optimizations"
            CompatibilityStatus.UNSUPPORTED -> "Core requirement missing on this device"
        }
        val overallDetail = when (overallStatus) {
            CompatibilityStatus.COMPATIBLE ->
                "All checked local capabilities pass. Video generation runs on Lufash AI's backend servers."
            CompatibilityStatus.LIMITED ->
                "The app adapts locally (animations, layout, storage checks) while keeping your chosen generation settings unchanged."
            CompatibilityStatus.UNSUPPORTED ->
                "One or more core Android, graphics, or video decoding requirements are not met on this device."
        }

        val overallSection = CompatibilitySectionResult(
            title = "Overall Compatibility Result",
            status = overallStatus,
            summary = overallSummary,
            detail = overallDetail
        )

        return DeviceCompatibilityReport(
            snapshot = snapshot,
            screenSizeClass = screenClass,
            deviceDetected = deviceSection,
            androidCompatibility = androidSection,
            screenCompatibility = screenSection,
            memoryStatus = memorySection,
            graphicsCompatibility = graphicsSection,
            videoPlaybackCompatibility = videoSection,
            storageStatus = storageSection,
            overallCompatibility = overallSection,
            limitations = limitations,
            adaptationsApplied = adaptations,
            shouldOptimizeAnimations = shouldOptimizeAnimations
        )
    }

    fun classifyScreenSize(shortestWidthDp: Int): ScreenSizeClass = when {
        shortestWidthDp < 360 -> ScreenSizeClass.SMALL
        shortestWidthDp >= 600 -> ScreenSizeClass.LARGE
        else -> ScreenSizeClass.MEDIUM
    }

    fun hasSufficientStorageForExport(context: Context, fileSizeBytes: Long): Boolean {
        val (total, available) = readInternalStorageBytes(context.applicationContext)
        if (total <= 0L) return true // Unknown FS; let OS write handle it.
        return available >= fileSizeBytes.coerceAtLeast(0L) + EXPORT_SAFETY_BUFFER_BYTES
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        val gb = 1024.0 * 1024.0 * 1024.0
        val mb = 1024.0 * 1024.0
        return when {
            safe >= gb -> String.format(Locale.US, "%.1f GB", safe / gb)
            safe >= mb -> String.format(Locale.US, "%.0f MB", safe / mb)
            else -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
        }
    }

    fun isLowMemoryCondition(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        if (am.isLowRamDevice) return true
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        if (info.totalMem <= 0L) return false
        return info.lowMemory || info.availMem in 1L..LOW_AVAILABLE_RAM_BYTES
    }

    fun checkResolutionPlaybackSupport(resolutionLabel: String): String? {
        val codecs = detectVideoCodecs()
        if (codecs.isEmpty()) return null
        val avc = codecs.firstOrNull { it.mimeType == "video/avc" }
        val want1080 = resolutionLabel.contains("1080")
        val want720 = resolutionLabel.contains("720")
        return when {
            want1080 && codecs.none { it.isSupported && it.supports1080p } ->
                "This device does not confirm 1080p hardware/software decoding. Playback may stutter or fail."
            want720 && codecs.none { it.isSupported && it.supports720p } ->
                "This device does not confirm 720p decoding support."
            avc != null && !avc.isSupported && codecs.none { it.isSupported } ->
                "No compatible MP4 video decoder was found on this device."
            else -> null
        }
    }

    private fun readInternalStorageBytes(context: Context): Pair<Long, Long> {
        return try {
            val stat = StatFs(context.filesDir.absolutePath)
            Pair(stat.totalBytes.coerceAtLeast(0L), stat.availableBytes.coerceAtLeast(0L))
        } catch (_: Exception) {
            Pair(0L, 0L)
        }
    }

    private fun readGlEsVersion(am: ActivityManager?): Triple<Int, Int, String> {
        val info = try {
            am?.deviceConfigurationInfo
        } catch (_: Exception) {
            null
        } ?: return Triple(2, 0, "Unknown")
        val req = info.reqGlEsVersion
        if (req <= 0) {
            return Triple(2, 0, info.glEsVersion.ifBlank { "Unknown" })
        }
        val major = (req and 0xFFFF0000.toInt()) ushr 16
        val minor = req and 0x0000FFFF
        return Triple(major, minor, "$major.$minor")
    }

    private fun readNetworkStatus(context: Context): NetworkStatusSummary {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return NetworkStatusSummary(false, false, "Unavailable")
            val active = cm.activeNetwork
                ?: return NetworkStatusSummary(false, false, "Offline")
            val caps = cm.getNetworkCapabilities(active)
                ?: return NetworkStatusSummary(false, false, "Offline")
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val transport = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> if (hasInternet) "Connected" else "Offline"
            }
            NetworkStatusSummary(
                isConnected = hasInternet,
                hasValidatedInternet = isValidated,
                transportLabel = transport
            )
        } catch (_: Exception) {
            NetworkStatusSummary(false, false, "Unavailable")
        }
    }

    private fun readPermissionStatuses(context: Context): List<PermissionStatusItem> {
        val items = mutableListOf<PermissionStatusItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            items.add(
                PermissionStatusItem(
                    name = "Render Notifications",
                    statusLabel = if (granted) "Granted" else "Not Granted",
                    isGranted = granted,
                    note = "Optional alerts when backend renders finish."
                )
            )
        } else {
            items.add(
                PermissionStatusItem(
                    name = "Render Notifications",
                    statusLabel = "Granted",
                    isGranted = true,
                    note = "Automatically enabled below Android 13."
                )
            )
        }

        val internetGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.INTERNET
        ) == PackageManager.PERMISSION_GRANTED
        items.add(
            PermissionStatusItem(
                name = "Internet & Network State",
                statusLabel = if (internetGranted) "Granted" else "Not Granted",
                isGranted = internetGranted,
                note = "Install-time permissions for login and cloud generation."
            )
        )

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val storageGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            items.add(
                PermissionStatusItem(
                    name = "Legacy Video Export Storage",
                    statusLabel = if (storageGranted) "Granted" else "Not Granted",
                    isGranted = storageGranted,
                    note = "Only used on Android 9 or older to save MP4 files."
                )
            )
        }

        items.add(
            PermissionStatusItem(
                name = "Photo & Video Picker",
                statusLabel = "Zero-Permission",
                isGranted = true,
                note = "Uses the privacy-safe Android Photo Picker."
            )
        )
        return items
    }

    private fun detectVideoCodecs(): List<VideoCodecSupport> {
        return try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val infos = codecList.codecInfos.orEmpty().filter { !it.isEncoder }
            TRACKED_CODECS.map { (label, mime) ->
                val matching = infos.filter { info ->
                    info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                }
                if (matching.isEmpty()) {
                    VideoCodecSupport(
                        label = label,
                        mimeType = mime,
                        isSupported = false,
                        isHardwareAccelerated = false,
                        supports720p = false,
                        supports1080p = false,
                        supports4k = false
                    )
                } else {
                    var hwAccel = false
                    var s720 = false
                    var s1080 = false
                    var s4k = false
                    matching.forEach { info ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            if (info.isHardwareAccelerated) hwAccel = true
                        } else if (!info.name.startsWith("OMX.google.", ignoreCase = true)) {
                            hwAccel = true
                        }
                        val videoCaps = try {
                            info.getCapabilitiesForType(mime)?.videoCapabilities
                        } catch (_: Exception) {
                            null
                        }
                        if (videoCaps != null) {
                            if (videoCaps.isSizeSupported(1280, 720)) s720 = true
                            if (videoCaps.isSizeSupported(1920, 1080)) s1080 = true
                            if (videoCaps.isSizeSupported(3840, 2160)) s4k = true
                        }
                    }
                    VideoCodecSupport(
                        label = label,
                        mimeType = mime,
                        isSupported = true,
                        isHardwareAccelerated = hwAccel,
                        supports720p = s720,
                        supports1080p = s1080,
                        supports4k = s4k
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
