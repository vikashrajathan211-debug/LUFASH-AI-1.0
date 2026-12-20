package com.example.data.local

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.model.VideoResolution
import java.util.Locale

enum class ThermalState(val label: String, val severity: Int) {
    UNKNOWN("Normal (Sensor N/A)", 0),
    NOMINAL("Cool", 0),
    LIGHT("Warm (Light)", 1),
    MODERATE("Warm (Moderate)", 2),
    SEVERE("Hot (Throttling)", 3),
    CRITICAL("Overheating", 4),
    EMERGENCY("Emergency Heat", 5);

    val shouldThrottle: Boolean get() = severity >= SEVERE.severity
    val mustAbort: Boolean get() = severity >= CRITICAL.severity
}

enum class RenderSafetyLevel {
    SAFE,
    WARNING,
    BLOCKED
}

data class RenderSafetyDecision(
    val level: RenderSafetyLevel,
    val message: String,
    val shouldThrottle: Boolean = false
)

data class HardwareEncoderInfo(
    val supportsAvcEncoding: Boolean,
    val isHardwareAccelerated: Boolean,
    val encoderName: String,
    val supports480p: Boolean,
    val supports720p: Boolean,
    val supports1080p: Boolean
)

data class DeviceResourceSnapshot(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val lowMemoryReported: Boolean,
    val isLowRamDevice: Boolean,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long,
    val glEsVersionMajor: Int,
    val glEsVersionMinor: Int,
    val glEsVersionLabel: String,
    val hasVulkanSupport: Boolean,
    val supportedAbis: List<String>,
    val is64Bit: Boolean,
    val encoderInfo: HardwareEncoderInfo,
    val nnapiAvailable: Boolean,
    val socLabel: String,
    val thermalState: ThermalState,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isPowerSaveMode: Boolean,
    val apiLevel: Int,
    val capturedAtMillis: Long = System.currentTimeMillis()
) {
    val supportedLocalResolutions: List<VideoResolution>
        get() = buildList {
            if (!encoderInfo.supportsAvcEncoding) {
                add(VideoResolution.RES_480P)
                return@buildList
            }
            if (encoderInfo.supports480p || (!encoderInfo.supports720p && !encoderInfo.supports1080p)) {
                add(VideoResolution.RES_480P)
            }
            if (encoderInfo.supports720p) {
                add(VideoResolution.RES_720P)
            }
            // Gate 1080p local encoding on sufficient RAM (> 2.5 GB total) to prevent OOM crashes.
            if (encoderInfo.supports1080p && (totalRamBytes == 0L || totalRamBytes >= 2_500L * 1024L * 1024L)) {
                add(VideoResolution.RES_1080P)
            }
            if (isEmpty()) {
                add(VideoResolution.RES_480P)
            }
        }

    val gpuAccelerationLabel: String
        get() = buildString {
            append("OpenGL ES $glEsVersionLabel")
            if (hasVulkanSupport) append(" · Vulkan")
        }

    val npuAccelerationLabel: String
        get() = if (nnapiAvailable) {
            if (socLabel.isNotBlank()) "NNAPI Reported ($socLabel)" else "NNAPI Available"
        } else {
            "Not reported on API $apiLevel"
        }

    val encoderLabel: String
        get() = when {
            !encoderInfo.supportsAvcEncoding -> "Unavailable"
            encoderInfo.isHardwareAccelerated -> "H.264 Hardware (${encoderInfo.encoderName.take(22)})"
            else -> "H.264 Software (${encoderInfo.encoderName.take(22)})"
        }
}

/**
 * Monitors live device RAM, internal storage, GPU/Vulkan, MediaCodec H.264 encoder,
 * NNAPI/NPU hint, thermal state, battery level, and power saver mode entirely on-device.
 */
object DeviceResourceMonitor {
    const val MIN_RENDER_STORAGE_BYTES: Long = 80L * 1024L * 1024L // 80 MB headroom
    const val MIN_RENDER_AVAILABLE_RAM_BYTES: Long = 220L * 1024L * 1024L // 220 MB free RAM
    const val WARN_AVAILABLE_RAM_BYTES: Long = 450L * 1024L * 1024L // 450 MB free RAM
    const val MIN_BATTERY_UNCHARGED_PERCENT: Int = 8
    const val WARN_BATTERY_UNCHARGED_PERCENT: Int = 18

    fun captureSnapshot(context: Context): DeviceResourceSnapshot {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val pm = appContext.packageManager
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val (totalStorage, availStorage) = readStorage(appContext)
        val (glMajor, glMinor, glLabel) = readGlEs(am)
        val hasVulkan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        } else {
            false
        }
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val is64Bit = abis.any { it.contains("64") }

        val encoder = detectAvcEncoder()
        val nnapiAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && is64Bit
        val socLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Build.SOC_MANUFACTURER.orEmpty(), Build.SOC_MODEL.orEmpty())
                .filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
                .joinToString(" ")
        } else {
            Build.HARDWARE.orEmpty().takeIf { !it.equals("unknown", ignoreCase = true) }.orEmpty()
        }

        val thermal = readThermalState(powerManager)
        val (batteryPct, charging) = readBattery(appContext)
        val powerSave = powerManager?.isPowerSaveMode == true

        return DeviceResourceSnapshot(
            totalRamBytes = memInfo.totalMem.coerceAtLeast(0L),
            availableRamBytes = memInfo.availMem.coerceAtLeast(0L),
            lowMemoryReported = memInfo.lowMemory,
            isLowRamDevice = am?.isLowRamDevice == true,
            totalStorageBytes = totalStorage,
            availableStorageBytes = availStorage,
            glEsVersionMajor = glMajor,
            glEsVersionMinor = glMinor,
            glEsVersionLabel = glLabel,
            hasVulkanSupport = hasVulkan,
            supportedAbis = abis,
            is64Bit = is64Bit,
            encoderInfo = encoder,
            nnapiAvailable = nnapiAvailable,
            socLabel = socLabel,
            thermalState = thermal,
            batteryPercent = batteryPct,
            isCharging = charging,
            isPowerSaveMode = powerSave,
            apiLevel = Build.VERSION.SDK_INT
        )
    }

    /**
     * Pure evaluator so resource safety rules are unit-testable without real sensors.
     */
    fun evaluateRenderSafety(
        snapshot: DeviceResourceSnapshot,
        estimatedOutputBytes: Long = 20L * 1024L * 1024L
    ): RenderSafetyDecision {
        if (!snapshot.encoderInfo.supportsAvcEncoding) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.BLOCKED,
                message = "No H.264/AVC video encoder was found on this device. Local MP4 rendering cannot run."
            )
        }
        if (snapshot.thermalState.mustAbort) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.BLOCKED,
                message = "Device temperature is too high (${snapshot.thermalState.label}). Let your phone cool down before rendering."
            )
        }
        if (snapshot.batteryPercent in 0..MIN_BATTERY_UNCHARGED_PERCENT && !snapshot.isCharging) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.BLOCKED,
                message = "Battery is critically low (${snapshot.batteryPercent}%). Connect a charger before starting on-device rendering."
            )
        }
        val requiredBytes = MIN_RENDER_STORAGE_BYTES + estimatedOutputBytes.coerceAtLeast(0L)
        if (snapshot.totalStorageBytes > 0L && snapshot.availableStorageBytes < requiredBytes) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.BLOCKED,
                message = "Not enough free storage (${DeviceCompatibilityScanner.formatBytes(snapshot.availableStorageBytes)} free). At least ${DeviceCompatibilityScanner.formatBytes(requiredBytes)} is required."
            )
        }
        if (snapshot.totalRamBytes > 0L && snapshot.availableRamBytes in 1L..MIN_RENDER_AVAILABLE_RAM_BYTES) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.BLOCKED,
                message = "Available RAM is critically low (${DeviceCompatibilityScanner.formatBytes(snapshot.availableRamBytes)} free). Close background apps and try again."
            )
        }
        if (snapshot.thermalState.shouldThrottle) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.WARNING,
                message = "Device is warm (${snapshot.thermalState.label}). Rendering will throttle slightly to prevent overheating.",
                shouldThrottle = true
            )
        }
        if (snapshot.lowMemoryReported ||
            (snapshot.totalRamBytes > 0L && snapshot.availableRamBytes in 1L..WARN_AVAILABLE_RAM_BYTES)
        ) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.WARNING,
                message = "Memory headroom is tight (${DeviceCompatibilityScanner.formatBytes(snapshot.availableRamBytes)} free). 480p or 720p is recommended.",
                shouldThrottle = true
            )
        }
        if (snapshot.batteryPercent in 0..WARN_BATTERY_UNCHARGED_PERCENT && !snapshot.isCharging) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.WARNING,
                message = "Battery is low (${snapshot.batteryPercent}%). Plugging in a charger is recommended during video encoding."
            )
        }
        if (snapshot.isPowerSaveMode) {
            return RenderSafetyDecision(
                level = RenderSafetyLevel.WARNING,
                message = "Battery Saver mode is active; on-device encoding may run slower.",
                shouldThrottle = true
            )
        }
        return RenderSafetyDecision(
            level = RenderSafetyLevel.SAFE,
            message = "Device resources look healthy for local MP4 rendering."
        )
    }

    fun detectAvcEncoder(): HardwareEncoderInfo {
        return try {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val candidates = list.codecInfos.orEmpty()
                .filter { it.isEncoder && it.supportedTypes.any { t -> t.equals("video/avc", ignoreCase = true) } }
            if (candidates.isEmpty()) {
                return HardwareEncoderInfo(
                    supportsAvcEncoding = false,
                    isHardwareAccelerated = false,
                    encoderName = "None",
                    supports480p = false,
                    supports720p = false,
                    supports1080p = false
                )
            }
            val preferred = candidates.firstOrNull { isHardwareCodec(it) } ?: candidates.first()
            val caps = try {
                preferred.getCapabilitiesForType("video/avc")?.videoCapabilities
            } catch (_: Exception) {
                null
            }
            HardwareEncoderInfo(
                supportsAvcEncoding = true,
                isHardwareAccelerated = isHardwareCodec(preferred),
                encoderName = preferred.name,
                supports480p = caps?.isSizeSupported(854, 480) != false && caps?.isSizeSupported(480, 854) != false,
                supports720p = caps?.isSizeSupported(1280, 720) != false && caps?.isSizeSupported(720, 1280) != false,
                supports1080p = caps?.isSizeSupported(1920, 1080) ?: false
            )
        } catch (_: Exception) {
            HardwareEncoderInfo(
                supportsAvcEncoding = false,
                isHardwareAccelerated = false,
                encoderName = "Unavailable",
                supports480p = false,
                supports720p = false,
                supports1080p = false
            )
        }
    }

    private fun isHardwareCodec(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            val name = info.name.lowercase(Locale.US)
            !name.startsWith("omx.google.") && !name.startsWith("c2.android.")
        }
    }

    private fun readStorage(context: Context): Pair<Long, Long> {
        return try {
            val stat = StatFs(context.filesDir.absolutePath)
            Pair(stat.totalBytes.coerceAtLeast(0L), stat.availableBytes.coerceAtLeast(0L))
        } catch (_: Exception) {
            Pair(0L, 0L)
        }
    }

    private fun readGlEs(am: ActivityManager?): Triple<Int, Int, String> {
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

    private fun readThermalState(pm: PowerManager?): ThermalState {
        if (pm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ThermalState.UNKNOWN
        }
        return try {
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalState.NOMINAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalState.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalState.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE -> ThermalState.SEVERE
                PowerManager.THERMAL_STATUS_CRITICAL -> ThermalState.CRITICAL
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalState.EMERGENCY
                else -> ThermalState.UNKNOWN
            }
        } catch (_: Exception) {
            ThermalState.UNKNOWN
        }
    }

    private fun readBattery(context: Context): Pair<Int, Boolean> {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return Pair(-1, false)
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            Pair(pct, charging)
        } catch (_: Exception) {
            Pair(-1, false)
        }
    }
}
