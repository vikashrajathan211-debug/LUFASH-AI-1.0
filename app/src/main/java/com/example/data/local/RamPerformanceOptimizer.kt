package com.example.data.local

import android.app.ActivityManager
import android.content.Context
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.model.VideoResolution
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * RAM-based performance optimization profiles for LUFASH 1.0.0 — MOBILE DEVICE.
 * IMPORTANT: These are optimization profiles only — NOT guaranteed model compatibility levels.
 * Full generation capability always depends on actual GPU/runtime support, installed model weights,
 * and passing hardware self-tests.
 */
enum class RamPerformanceProfile(
    val label: String,
    val ramBandLabel: String,
    val isSixGbPlusTier: Boolean,
    val maxSafeRamFraction: Double,
    val preferredBatchSize: Int,
    val maxRecommendedFps: Int,
    val maxRecommendedResolution: VideoResolution,
    val prefersQuantizedModel: Boolean,
    val temporalConsistencyTarget: String
) {
    MINIMUM_RESOURCE(
        label = "Minimum Resource Mode",
        ramBandLabel = "Below 4GB RAM",
        isSixGbPlusTier = false,
        maxSafeRamFraction = 0.35,
        preferredBatchSize = 1,
        maxRecommendedFps = 12,
        maxRecommendedResolution = VideoResolution.RES_480P,
        prefersQuantizedModel = true,
        temporalConsistencyTarget = "Basic frame coherence (lightweight)"
    ),
    BASIC_VIDEO(
        label = "Basic Video Generation Mode",
        ramBandLabel = "4GB–6GB RAM",
        isSixGbPlusTier = false,
        maxSafeRamFraction = 0.42,
        preferredBatchSize = 1,
        maxRecommendedFps = 16,
        maxRecommendedResolution = VideoResolution.RES_480P,
        prefersQuantizedModel = true,
        temporalConsistencyTarget = "Standard temporal consistency"
    ),
    ENHANCED_VIDEO(
        label = "Enhanced Video Generation Mode",
        ramBandLabel = "Above 6GB RAM",
        isSixGbPlusTier = true,
        maxSafeRamFraction = 0.48,
        preferredBatchSize = 2,
        maxRecommendedFps = 24,
        maxRecommendedResolution = VideoResolution.RES_720P,
        prefersQuantizedModel = true,
        temporalConsistencyTarget = "Enhanced temporal & subject consistency"
    ),
    HIGH_PERFORMANCE(
        label = "High Performance Mode",
        ramBandLabel = "8GB–12GB RAM",
        isSixGbPlusTier = true,
        maxSafeRamFraction = 0.52,
        preferredBatchSize = 2,
        maxRecommendedFps = 24,
        maxRecommendedResolution = VideoResolution.RES_1080P,
        prefersQuantizedModel = true,
        temporalConsistencyTarget = "High temporal stability & reference retention"
    ),
    ADVANCED_PERFORMANCE(
        label = "Advanced Performance Mode",
        ramBandLabel = "Above 12GB RAM",
        isSixGbPlusTier = true,
        maxSafeRamFraction = 0.55,
        preferredBatchSize = 4,
        maxRecommendedFps = 30,
        maxRecommendedResolution = VideoResolution.RES_1080P,
        prefersQuantizedModel = false,
        temporalConsistencyTarget = "Maximum supported temporal & character consistency"
    )
}

/**
 * Dynamic quality priority order enforced when selecting resolution, FPS, and batching.
 */
enum class QualityPriority(val rank: Int, val label: String) {
    GENUINE_VIDEO_GENERATION(1, "Genuine video generation"),
    NATURAL_SUBJECT_MOVEMENT(2, "Natural subject movement"),
    CHARACTER_CONSISTENCY(3, "Character consistency"),
    FRAME_STABILITY(4, "Frame stability"),
    OUTPUT_QUALITY(5, "Output quality"),
    PROCESSING_SPEED(6, "Processing speed")
}

data class DynamicQualityPlan(
    val ramProfile: RamPerformanceProfile,
    val enhancedModeEnabled: Boolean,
    val safeAiBudgetBytes: Long,
    val safeAiBudgetLabel: String,
    val osHeadroomReserveLabel: String,
    val selectedModelName: String?,
    val targetResolution: VideoResolution,
    val targetFps: Int,
    val safeBatchSize: Int,
    val enableImageToVideo: Boolean,
    val enableReferenceCharacterConsistency: Boolean,
    val prefersQuantizedOrOptimized: Boolean,
    val temporalConsistencyMode: String,
    val priorities: List<QualityPriority>,
    val statusNote: String
)

object RamProfileSelector {
    private const val BYTES_PER_GIB = 1024.0 * 1024.0 * 1024.0

    fun selectProfile(totalRamBytes: Long): RamPerformanceProfile {
        val gb = if (totalRamBytes > 0L) totalRamBytes / BYTES_PER_GIB else 0.0
        return when {
            gb < 4.0 -> RamPerformanceProfile.MINIMUM_RESOURCE
            gb <= 6.0 -> RamPerformanceProfile.BASIC_VIDEO
            gb < 8.0 -> RamPerformanceProfile.ENHANCED_VIDEO
            gb <= 12.0 -> RamPerformanceProfile.HIGH_PERFORMANCE
            else -> RamPerformanceProfile.ADVANCED_PERFORMANCE
        }
    }
}

object DynamicQualitySelector {
    private const val MIB = 1024L * 1024L
    private const val GIB = 1024L * MIB
    private const val MIN_OS_RESERVE_STANDARD = 768L * MIB
    private const val MIN_OS_RESERVE_ENHANCED = 1280L * MIB

    /**
     * Never allocates all available RAM to AI generation, and never enables Enhanced Mode
     * solely based on RAM size when GPU/runtime/model checks have not passed.
     */
    fun buildPlan(
        totalRamBytes: Long,
        availableRamBytes: Long,
        lowRamDevice: Boolean,
        thermalSafe: Boolean,
        vulkanSupported: Boolean,
        runtimeBundled: Boolean,
        modelInstalled: Boolean,
        installedModelName: String?,
        hardwareTestsPassed: Boolean,
        modelSupportedResolutions: List<VideoResolution> = listOf(VideoResolution.RES_480P),
        modelSupportsImageToVideo: Boolean = false,
        modelSupportsCharacterConsistency: Boolean = false
    ): DynamicQualityPlan {
        val ramProfile = RamProfileSelector.selectProfile(totalRamBytes)
        val osReserve = if (ramProfile.isSixGbPlusTier) MIN_OS_RESERVE_ENHANCED else MIN_OS_RESERVE_STANDARD

        // Cap AI memory strictly below currently available RAM so Android OS remains responsive.
        val budgetByFraction = (availableRamBytes.coerceAtLeast(0L) * ramProfile.maxSafeRamFraction).toLong()
        val budgetLeavingReserve = (availableRamBytes - osReserve).coerceAtLeast(0L)
        val safeBudgetBytes = if (lowRamDevice) {
            min(budgetByFraction, 512L * MIB)
        } else {
            min(budgetByFraction, budgetLeavingReserve)
        }.coerceAtLeast(0L)

        // Enhanced Mode requires BOTH 6GB+ RAM tier AND passing real hardware/runtime/model checks.
        val enhancedEnabled = ramProfile.isSixGbPlusTier &&
            runtimeBundled &&
            modelInstalled &&
            hardwareTestsPassed &&
            !lowRamDevice &&
            thermalSafe

        val allowedResolutions = modelSupportedResolutions.ifEmpty { listOf(VideoResolution.RES_480P) }
        val targetResolution = pickBestResolution(
            allowedResolutions = allowedResolutions,
            profileCap = ramProfile.maxRecommendedResolution,
            safeBudgetBytes = safeBudgetBytes,
            thermalSafe = thermalSafe
        )

        val targetFps = when {
            !thermalSafe || lowRamDevice -> 12
            safeBudgetBytes >= 3L * GIB && ramProfile.isSixGbPlusTier -> ramProfile.maxRecommendedFps
            safeBudgetBytes >= (1536L * MIB) -> min(ramProfile.maxRecommendedFps, 24)
            else -> min(ramProfile.maxRecommendedFps, 16)
        }

        // Increase batch size ONLY when safe memory headroom, GPU acceleration, runtime, and model all align.
        val safeBatchSize = when {
            !enhancedEnabled || !vulkanSupported -> 1
            safeBudgetBytes >= 4L * GIB && ramProfile == RamPerformanceProfile.ADVANCED_PERFORMANCE ->
                ramProfile.preferredBatchSize.coerceAtMost(4)
            safeBudgetBytes >= (2200L * MIB) -> ramProfile.preferredBatchSize.coerceAtMost(2)
            else -> 1
        }

        val statusNote = when {
            ramProfile.isSixGbPlusTier && (!runtimeBundled || !modelInstalled || !hardwareTestsPassed) ->
                "${ramProfile.label} detected (${ramProfile.ramBandLabel}), but Enhanced Mode is NOT active because GPU/runtime/model compatibility checks did not pass. RAM alone does not guarantee video generation."
            enhancedEnabled ->
                "${ramProfile.label} active with ${DeviceCompatibilityScanner.formatBytes(safeBudgetBytes)} safe AI budget (OS reserve kept free)."
            else ->
                "${ramProfile.label} (${ramProfile.ramBandLabel}) optimization profile — not a guarantee of model compatibility."
        }

        return DynamicQualityPlan(
            ramProfile = ramProfile,
            enhancedModeEnabled = enhancedEnabled,
            safeAiBudgetBytes = safeBudgetBytes,
            safeAiBudgetLabel = if (availableRamBytes > 0L) {
                DeviceCompatibilityScanner.formatBytes(safeBudgetBytes)
            } else {
                "Unavailable"
            },
            osHeadroomReserveLabel = DeviceCompatibilityScanner.formatBytes(osReserve),
            selectedModelName = installedModelName,
            targetResolution = targetResolution,
            targetFps = targetFps,
            safeBatchSize = safeBatchSize,
            enableImageToVideo = enhancedEnabled && modelSupportsImageToVideo,
            enableReferenceCharacterConsistency = enhancedEnabled && modelSupportsCharacterConsistency,
            prefersQuantizedOrOptimized = ramProfile.prefersQuantizedModel || safeBudgetBytes < 4L * GIB,
            temporalConsistencyMode = if (enhancedEnabled) {
                ramProfile.temporalConsistencyTarget
            } else {
                "Standard (pending compatible runtime & model)"
            },
            priorities = QualityPriority.entries,
            statusNote = statusNote
        )
    }

    private fun pickBestResolution(
        allowedResolutions: List<VideoResolution>,
        profileCap: VideoResolution,
        safeBudgetBytes: Long,
        thermalSafe: Boolean
    ): VideoResolution {
        val rank: (VideoResolution) -> Int = { res ->
            when (res) {
                VideoResolution.RES_480P -> 1
                VideoResolution.RES_720P -> 2
                VideoResolution.RES_1080P -> 3
                VideoResolution.RES_4K -> 4
            }
        }
        val budgetMaxRank = when {
            !thermalSafe -> 1
            safeBudgetBytes >= 4L * GIB -> 3
            safeBudgetBytes >= (2L * GIB) -> 2
            else -> 1
        }
        val maxAllowedRank = min(rank(profileCap), budgetMaxRank)
        // Pick the highest actually supported resolution within budget — never lower unnecessarily.
        return allowedResolutions
            .filter { rank(it) <= maxAllowedRank }
            .maxByOrNull { rank(it) }
            ?: VideoResolution.RES_480P
    }
}

enum class SmartMemoryAction {
    CONTINUE,
    TRIM_BUFFERS,
    REDUCE_BATCH,
    SAFE_STOP
}

data class SmartMemoryCheckResult(
    val action: SmartMemoryAction,
    val availableRamBytes: Long,
    val recommendedBatchSize: Int,
    val message: String,
    val preservedResults: List<String>
)

/**
 * Monitors available Android RAM during generation where platform permits, clears
 * temporary inference buffers, reduces batch size on pressure, stops safely on low-memory,
 * and tracks any partial generated artifacts to preserve during recovery.
 */
class SmartMemoryManager(
    initialBatchSize: Int,
    private val minSafeFreeBytes: Long = 600L * 1024L * 1024L,
    private val trimThresholdBytes: Long = 1400L * 1024L * 1024L
) {
    var currentBatchSize: Int = initialBatchSize.coerceAtLeast(1)
        private set

    private val tempBuffers = mutableListOf<ByteBuffer>()
    private val preservedResults = mutableListOf<String>()

    fun registerTempBuffer(buffer: ByteBuffer) {
        tempBuffers.add(buffer)
    }

    fun recordPartialResult(pathOrId: String) {
        if (pathOrId.isNotBlank() && !preservedResults.contains(pathOrId)) {
            preservedResults.add(pathOrId)
        }
    }

    fun getPreservedResults(): List<String> = preservedResults.toList()

    fun clearTempBuffers() {
        for (buf in tempBuffers) {
            runCatching { buf.clear() }
        }
        tempBuffers.clear()
    }

    fun releaseAll() {
        clearTempBuffers()
        System.gc()
    }

    fun check(context: Context): SmartMemoryCheckResult {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        return evaluate(
            availableRamBytes = info.availMem,
            lowMemoryFlag = info.lowMemory
        )
    }

    fun evaluate(availableRamBytes: Long, lowMemoryFlag: Boolean): SmartMemoryCheckResult {
        return when {
            lowMemoryFlag || (availableRamBytes in 1L until minSafeFreeBytes) -> {
                clearTempBuffers()
                currentBatchSize = 1
                SmartMemoryCheckResult(
                    action = SmartMemoryAction.SAFE_STOP,
                    availableRamBytes = availableRamBytes,
                    recommendedBatchSize = 1,
                    message = "Operating system reported low memory; stopped safely and released temporary buffers.",
                    preservedResults = preservedResults.toList()
                )
            }
            availableRamBytes in minSafeFreeBytes until trimThresholdBytes && currentBatchSize > 1 -> {
                clearTempBuffers()
                currentBatchSize = (currentBatchSize / 2).coerceAtLeast(1)
                SmartMemoryCheckResult(
                    action = SmartMemoryAction.REDUCE_BATCH,
                    availableRamBytes = availableRamBytes,
                    recommendedBatchSize = currentBatchSize,
                    message = "Memory pressure detected; cleared temporary buffers and reduced batch size to $currentBatchSize.",
                    preservedResults = preservedResults.toList()
                )
            }
            availableRamBytes in minSafeFreeBytes until trimThresholdBytes -> {
                clearTempBuffers()
                SmartMemoryCheckResult(
                    action = SmartMemoryAction.TRIM_BUFFERS,
                    availableRamBytes = availableRamBytes,
                    recommendedBatchSize = currentBatchSize,
                    message = "Moderate memory usage; released unused temporary buffers.",
                    preservedResults = preservedResults.toList()
                )
            }
            else -> SmartMemoryCheckResult(
                action = SmartMemoryAction.CONTINUE,
                availableRamBytes = availableRamBytes,
                recommendedBatchSize = currentBatchSize,
                message = "Memory headroom healthy.",
                preservedResults = preservedResults.toList()
            )
        }
    }
}
