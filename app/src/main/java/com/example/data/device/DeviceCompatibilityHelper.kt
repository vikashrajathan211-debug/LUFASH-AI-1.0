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
    // Android has no strict RAM gate for Lufash AI; video generation runs on the cloud provider.
    const val MIN_ANDROID_API_LEVEL: Int = Build.VERSION_CODES.Q // Android 10 (API 29)

    fun evaluate(
        totalRamBytes: Long,
        androidApiLevel: Int = Build.VERSION.SDK_INT,
        androidReleaseName: String = Build.VERSION.RELEASE ?: androidApiLevel.toString()
    ): DeviceCompatibilityResult {
        val meetsOs = androidApiLevel >= MIN_ANDROID_API_LEVEL
        return DeviceCompatibilityResult(
            isSupported = meetsOs,
            totalRamBytes = totalRamBytes.coerceAtLeast(0L),
            androidApiLevel = androidApiLevel,
            androidReleaseName = androidReleaseName,
            meetsRamRequirement = true,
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
