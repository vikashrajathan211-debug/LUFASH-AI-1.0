package com.example.data.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.util.Locale

data class DeviceCompatibilityResult(
    val isSupported: Boolean,
    val totalRamBytes: Long,
    val androidApiLevel: Int,
    val androidReleaseName: String,
    val meetsRamRequirement: Boolean,
    val meetsOsRequirement: Boolean
) {
    val reportedRamGb: String
        get() {
            val gb = totalRamBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f", gb)
        }
}

object DeviceCompatibilityHelper {
    // Marketed "6 GB RAM" Android phones commonly report ~5.3–5.8 GiB usable kernel memory.
    const val MIN_RAM_BYTES_FOR_6GB_CLASS: Long = 5_300_000_000L
    const val MIN_ANDROID_API_LEVEL: Int = Build.VERSION_CODES.Q // Android 10 (API 29)

    fun evaluate(
        totalRamBytes: Long,
        androidApiLevel: Int = Build.VERSION.SDK_INT,
        androidReleaseName: String = Build.VERSION.RELEASE ?: androidApiLevel.toString()
    ): DeviceCompatibilityResult {
        val meetsRam = totalRamBytes >= MIN_RAM_BYTES_FOR_6GB_CLASS
        val meetsOs = androidApiLevel >= MIN_ANDROID_API_LEVEL
        return DeviceCompatibilityResult(
            isSupported = meetsRam && meetsOs,
            totalRamBytes = totalRamBytes.coerceAtLeast(0L),
            androidApiLevel = androidApiLevel,
            androidReleaseName = androidReleaseName,
            meetsRamRequirement = meetsRam,
            meetsOsRequirement = meetsOs
        )
    }

    fun checkDevice(context: Context): DeviceCompatibilityResult {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        return evaluate(totalRamBytes = info.totalMem)
    }
}
