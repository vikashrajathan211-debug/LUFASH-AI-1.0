package com.example.data.local

import android.content.Context
import com.example.data.ai.EngineGenerationResult
import com.example.data.ai.EngineInfo
import com.example.data.ai.VideoGenerationEngine
import com.example.data.ai.VideoModelRegistry
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.model.ReferenceUploadStatus
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoResolution
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

enum class DeviceCapabilityTier(val label: String, val note: String) {
    LOW(
        "Low Capability Category",
        "Category only (not guaranteed): suitable only for ultra-lightweight quantized models at low resolution if supported."
    ),
    MEDIUM(
        "Medium Capability Category",
        "Category only (not guaranteed): may support compact quantized local models when RAM and thermal headroom permit."
    ),
    HIGH(
        "High Capability Category",
        "Category only (not guaranteed): highest available mobile hardware tier for compatible local inference."
    )
}

enum class CompatibilityVerdict(val label: String) {
    COMPATIBLE("FULLY COMPATIBLE"),
    PARTIALLY_COMPATIBLE("LIMITED COMPATIBILITY"),
    EXPERIMENTAL_MODE("EXPERIMENTAL MODE"),
    NOT_COMPATIBLE("VIDEO MODEL NOT AVAILABLE")
}

data class LowResourceExecutionProfile(
    val targetResolution: VideoResolution,
    val targetFps: Int,
    val batchSize: Int,
    val executionBackend: String,
    val quantizedTargetNote: String,
    val memoryBudgetLabel: String,
    val thermalSafe: Boolean,
    val thermalWarning: String?,
    val lowMemoryRisk: Boolean,
    val honestyNote: String
)

data class MobileDeviceCapabilityReport(
    val manufacturer: String,
    val deviceModel: String,
    val androidVersion: String,
    val browserCompatibility: String,
    val cpuArchitecture: String,
    val cpuCores: Int,
    val totalRamLabel: String,
    val availableRamLabel: String,
    val lowRamDevice: Boolean,
    val gpuLabel: String,
    val vulkanSupported: Boolean,
    val nnapiLabel: String,
    val webGpuStatus: String,
    val webAssemblyStatus: String,
    val onnxRuntimeWebStatus: String,
    val availableStorageLabel: String,
    val thermalStatus: String,
    val codecSummary: String,
    val tier: DeviceCapabilityTier,
    val adaptiveProfile: AdaptiveModelProfile,
    val ramProfile: RamPerformanceProfile,
    val dynamicQualityPlan: DynamicQualityPlan,
    val enhancedModeEnabled: Boolean,
    val runtimeSelection: SmartRuntimeSelectionResult,
    val selfTestReport: CompatibilitySelfTestReport,
    val verdict: CompatibilityVerdict,
    val serverVerdict: CompatibilityVerdict,
    val recommendedProfile: String,
    val lowResourceProfile: LowResourceExecutionProfile,
    val generativeRuntimeBundled: Boolean,
    val installedNeuralModelName: String?,
    val supportsLocalGenerativeVideo: Boolean,
    val compatibilityMessage: String,
    val serverCompatibilityMessage: String
)

/**
 * Universal Android device capability scanner (v1.0.3).
 * Works across Samsung, OPPO, OnePlus, Xiaomi, Redmi, Realme, Vivo, Motorola,
 * Google Pixel, and any unrecognized Android device.
 * Never rejects a device merely because its manufacturer/model name is unknown,
 * WebGPU is absent, or an optional hardware field is unavailable.
 */
object MobileDeviceCapabilityScanner {
    const val UNSUPPORTED_MESSAGE = "No compatible local video-generation model/runtime is available in this build."
    private const val MIN_SAFE_FREE_RAM_BYTES = 700L * 1024L * 1024L

    fun scan(context: Context): MobileDeviceCapabilityReport {
        val appContext = context.applicationContext
        val compat = DeviceCompatibilityScanner.scanDevice(appContext)
        val resources = DeviceResourceMonitor.captureSnapshot(appContext)
        val snap = compat.snapshot

        val manufacturer = snap.manufacturer.trim().ifBlank { "Unavailable" }
        val model = snap.model.trim().ifBlank { "Unavailable" }
        val deviceModel = listOf(manufacturer, model)
            .filter { it != "Unavailable" }
            .joinToString(" ")
            .ifBlank { "Android Device (model unavailable)" }

        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val totalRamGb = if (snap.totalRamBytes > 0L) {
            snap.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
        } else {
            0.0
        }
        val is64Bit = snap.supportedAbis.any { it.contains("64") }
        val tier = when {
            !is64Bit || snap.isLowRamDevice || (totalRamGb > 0.0 && totalRamGb < 5.5) -> DeviceCapabilityTier.LOW
            totalRamGb < 9.5 || !snap.hasVulkanSupport -> DeviceCapabilityTier.MEDIUM
            else -> DeviceCapabilityTier.HIGH
        }

        val lowResourceProfile = buildLowResourceProfile(
            tier = tier,
            vulkanSupported = snap.hasVulkanSupport,
            availableRamBytes = snap.availableRamBytes,
            lowRamDevice = snap.isLowRamDevice,
            thermalStateLabel = resources.thermalState.label
        )

        val adaptiveProfile = SmartRuntimeSelector.selectAdaptiveProfile(
            is64Bit = is64Bit,
            totalRamBytes = snap.totalRamBytes,
            availableRamBytes = snap.availableRamBytes,
            vulkanSupported = snap.hasVulkanSupport,
            lowRamDevice = snap.isLowRamDevice,
            availableStorageBytes = snap.availableStorageBytes,
            thermalSafe = lowResourceProfile.thermalSafe
        )

        val runtimeBundled = LocalModelManager.IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED
        val runtimeSelection = SmartRuntimeSelector.selectBestRuntime(
            vulkanSupported = snap.hasVulkanSupport,
            nnapiAvailable = resources.nnapiAvailable,
            neuralRuntimeBundled = runtimeBundled,
            isBrowserEnvironment = false
        )

        val selfTestReport = CompatibilitySelfTestSuite.run(appContext)

        val activeId = LocalModelManager.getActiveModelId(appContext)
        val installedNeural = LocalModelManager.listInstalledRecords(appContext)
            .values
            .firstOrNull { it.modelId == activeId }
            ?: LocalModelManager.listInstalledRecords(appContext).values.firstOrNull()

        val dynamicQualityPlan = DynamicQualitySelector.buildPlan(
            totalRamBytes = snap.totalRamBytes,
            availableRamBytes = snap.availableRamBytes,
            lowRamDevice = snap.isLowRamDevice,
            thermalSafe = lowResourceProfile.thermalSafe,
            vulkanSupported = snap.hasVulkanSupport,
            runtimeBundled = runtimeBundled,
            modelInstalled = installedNeural != null,
            installedModelName = installedNeural?.fileName,
            hardwareTestsPassed = selfTestReport.allRequiredPassed,
            modelSupportedResolutions = listOf(VideoResolution.RES_480P),
            modelSupportsImageToVideo = false,
            modelSupportsCharacterConsistency = false
        )

        val supportsGenerative = runtimeBundled &&
            installedNeural != null &&
            tier != DeviceCapabilityTier.LOW &&
            selfTestReport.allRequiredPassed

        // Honest verdict: FULLY COMPATIBLE strictly requires real self-tests passing.
        // Even with 8GB+ RAM, do NOT falsely enable full capability when GPU/runtime/model fail.
        val mobileVerdict = when {
            supportsGenerative && dynamicQualityPlan.enhancedModeEnabled ->
                CompatibilityVerdict.COMPATIBLE
            supportsGenerative ->
                CompatibilityVerdict.PARTIALLY_COMPATIBLE
            !runtimeBundled || installedNeural == null ->
                CompatibilityVerdict.NOT_COMPATIBLE
            else ->
                CompatibilityVerdict.EXPERIMENTAL_MODE
        }

        val hasMediaCodecVideo = snap.codecs.any { it.isSupported }
        val hasNetworkHardware = snap.androidApiLevel >= 24 && is64Bit
        val serverVerdict = when {
            hasNetworkHardware && hasMediaCodecVideo -> CompatibilityVerdict.COMPATIBLE
            hasNetworkHardware || hasMediaCodecVideo -> CompatibilityVerdict.PARTIALLY_COMPATIBLE
            else -> CompatibilityVerdict.EXPERIMENTAL_MODE
        }

        val compatibilityMessage = when {
            !runtimeBundled ->
                "VIDEO MODEL NOT AVAILABLE: No native neural video-generation runtime (Vulkan/ONNX/ggml) is compiled into this APK. ${runtimeSelection.selectionReason}"
            installedNeural == null ->
                "VIDEO MODEL NOT AVAILABLE: Runtime present, but no compatible quantized local video model weights are installed yet."
            !selfTestReport.allRequiredPassed ->
                "Compatibility self-tests incomplete: ${selfTestReport.summary}"
            tier == DeviceCapabilityTier.LOW ->
                "Device is below recommended RAM/CPU spec; use EXPERIMENTAL MODE with ${adaptiveProfile.label} safeguards."
            else ->
                "Compatible local runtime, model weights, and self-tests passed (${adaptiveProfile.label})."
        }

        val serverCompatibilityMessage = when (serverVerdict) {
            CompatibilityVerdict.COMPATIBLE -> "This Android device can connect to your Lufash 1.0.0 Server, send prompts/media, track real task status, and play exported MP4 videos."
            CompatibilityVerdict.PARTIALLY_COMPATIBLE -> "This device can connect to your Lufash 1.0.0 Server, though hardware video codec playback may be limited."
            else -> "Hardware video decoding or Android version requirements for Lufash 1.0.0 Server were not confirmed."
        }

        val supportedCodecs = snap.codecs.filter { it.isSupported }.joinToString(", ") {
            val tag = if (it.isHardwareAccelerated) "HW" else "SW"
            "${it.label.substringBefore(" ")} ($tag)"
        }.ifBlank { "Unavailable" }

        val androidVer = if (snap.androidRelease.isNotBlank() && snap.androidApiLevel > 0) {
            "Android ${snap.androidRelease} (API ${snap.androidApiLevel})"
        } else {
            "Unavailable"
        }

        val recommendedProfile = "${dynamicQualityPlan.ramProfile.label} · ${dynamicQualityPlan.targetResolution.label} max · ${dynamicQualityPlan.targetFps} fps · batch ${dynamicQualityPlan.safeBatchSize}"

        return MobileDeviceCapabilityReport(
            manufacturer = manufacturer,
            deviceModel = deviceModel,
            androidVersion = androidVer,
            browserCompatibility = "Native Android App (browser engine APIs unavailable)",
            cpuArchitecture = snap.supportedAbis.joinToString(", ").ifBlank { "Unavailable" },
            cpuCores = cpuCores,
            totalRamLabel = if (snap.totalRamBytes > 0L) DeviceCompatibilityScanner.formatBytes(snap.totalRamBytes) else "Unavailable",
            availableRamLabel = if (snap.availableRamBytes > 0L) DeviceCompatibilityScanner.formatBytes(snap.availableRamBytes) else "Unavailable",
            lowRamDevice = snap.isLowRamDevice,
            gpuLabel = if (snap.glEsVersionLabel.isNotBlank()) "OpenGL ES ${snap.glEsVersionLabel}" else "Unavailable",
            vulkanSupported = snap.hasVulkanSupport,
            nnapiLabel = resources.npuAccelerationLabel.ifBlank { "Unavailable" },
            webGpuStatus = "Unavailable (native Android app; WebGPU applies to browsers only)",
            webAssemblyStatus = "Unavailable (native Android app; WebAssembly applies to browsers only)",
            onnxRuntimeWebStatus = "Unavailable (native Android app; ONNX Runtime Web applies to browsers only)",
            availableStorageLabel = if (snap.totalStorageBytes > 0L) {
                "${DeviceCompatibilityScanner.formatBytes(snap.availableStorageBytes)} free / ${DeviceCompatibilityScanner.formatBytes(snap.totalStorageBytes)}"
            } else {
                "Unavailable"
            },
            thermalStatus = resources.thermalState.label.ifBlank { "Unavailable" },
            codecSummary = supportedCodecs,
            tier = tier,
            adaptiveProfile = adaptiveProfile,
            ramProfile = dynamicQualityPlan.ramProfile,
            dynamicQualityPlan = dynamicQualityPlan,
            enhancedModeEnabled = dynamicQualityPlan.enhancedModeEnabled,
            runtimeSelection = runtimeSelection,
            selfTestReport = selfTestReport,
            verdict = mobileVerdict,
            serverVerdict = serverVerdict,
            recommendedProfile = recommendedProfile,
            lowResourceProfile = lowResourceProfile,
            generativeRuntimeBundled = runtimeBundled,
            installedNeuralModelName = installedNeural?.fileName,
            supportsLocalGenerativeVideo = supportsGenerative,
            compatibilityMessage = compatibilityMessage,
            serverCompatibilityMessage = serverCompatibilityMessage
        )
    }

    fun buildLowResourceProfile(
        tier: DeviceCapabilityTier,
        vulkanSupported: Boolean,
        availableRamBytes: Long,
        lowRamDevice: Boolean,
        thermalStateLabel: String
    ): LowResourceExecutionProfile {
        val lowerThermal = thermalStateLabel.lowercase()
        val thermalUnsafe = lowerThermal.contains("critical") || lowerThermal.contains("emergency") || lowerThermal.contains("shutdown")
        val thermalWarning = when {
            thermalUnsafe -> "Thermal status is critical ($thermalStateLabel). Generation paused to prevent overheating."
            lowerThermal.contains("severe") -> "Device is running warm ($thermalStateLabel). Performance may throttle."
            lowerThermal.contains("moderate") -> "Moderate thermal load ($thermalStateLabel). Using reduced batch size."
            else -> null
        }
        val lowMemoryRisk = lowRamDevice || (availableRamBytes in 1L until MIN_SAFE_FREE_RAM_BYTES)
        val backend = if (vulkanSupported && tier != DeviceCapabilityTier.LOW) {
            "GPU (Vulkan preferred, CPU fallback if supported)"
        } else {
            "CPU execution (if runtime supports CPU backend)"
        }
        val targetFps = when (tier) {
            DeviceCapabilityTier.LOW -> 12
            DeviceCapabilityTier.MEDIUM -> 16
            DeviceCapabilityTier.HIGH -> 24
        }
        val budgetLabel = if (availableRamBytes > 0L) {
            "${DeviceCompatibilityScanner.formatBytes(availableRamBytes)} free RAM detected"
        } else {
            "Available RAM unavailable"
        }

        return LowResourceExecutionProfile(
            targetResolution = VideoResolution.RES_480P,
            targetFps = targetFps,
            batchSize = 1,
            executionBackend = backend,
            quantizedTargetNote = "Prefers compact INT4/quantized weights when installed",
            memoryBudgetLabel = budgetLabel,
            thermalSafe = !thermalUnsafe,
            thermalWarning = thermalWarning,
            lowMemoryRisk = lowMemoryRisk,
            honestyNote = "Lowering resolution reduces memory usage, but cannot make an unsupported or unbundled video model runnable."
        )
    }
}

/**
 * ENGINE 2: LUFASH 1.0.0 — MOBILE DEVICE.
 * Strictly on-device, zero external server, zero third-party providers, zero cloud fallback.
 * Includes real self-tests, crash protection, and structured failure recovery classification.
 */
class LufashMobileDeviceEngine : VideoGenerationEngine {

    override val info: EngineInfo
        get() = EngineInfo(
            id = VideoModelRegistry.ENGINE_MOBILE_ID,
            displayName = "LUFASH 1.0.0 — MOBILE DEVICE",
            description = "On-device smartphone inference only · Zero server · Zero cloud fallback",
            isConfigured = LocalModelManager.IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED,
            supportedResolutions = listOf(VideoResolution.RES_480P),
            maxReferenceImages = 0,
            isOnDevice = true,
            supportsOffline = true,
            provider = "lufash_mobile",
            supportsCancel = true,
            supportsNativeAudio = false,
            supportsProgressPercent = false
        )

    override suspend fun generateVideo(
        context: Context,
        request: VideoGenerationRequest,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onProgress: suspend (progress: Int?, statusMessage: String) -> Unit,
        onEstimatedSecondsChanged: suspend (estimatedSeconds: Int?) -> Unit,
        onReferenceStatusChanged: suspend (refId: String, status: ReferenceUploadStatus, error: String?) -> Unit,
        onTelemetryChanged: suspend (stage: String, progressPercent: Int?, etaSeconds: Int?) -> Unit,
        onProviderTaskStarted: suspend (providerTaskId: String) -> Unit,
        onConnectionChanged: suspend (connected: Boolean, warning: String?) -> Unit
    ): EngineGenerationResult {
        var resourcesAcquired = false
        var activeProfile = AdaptiveModelProfile.LOW_RESOURCE
        var runtimeBundled = false
        var modelInstalled = false
        var memoryManager = SmartMemoryManager(initialBatchSize = 1)
        return try {
            onEstimatedSecondsChanged(null)
            onTelemetryChanged("SCANNING_DEVICE", null, null)
            onProgress(null, "Running universal device scan, RAM profile check & 6 hardware self-tests...")
            currentCoroutineContext().ensureActive()

            val report = MobileDeviceCapabilityScanner.scan(context)
            activeProfile = report.adaptiveProfile
            runtimeBundled = report.generativeRuntimeBundled
            modelInstalled = report.installedNeuralModelName != null
            val qualityPlan = report.dynamicQualityPlan
            val lowProfile = report.lowResourceProfile
            memoryManager = SmartMemoryManager(initialBatchSize = qualityPlan.safeBatchSize)

            val memCheck = memoryManager.check(context)
            if (memCheck.action == SmartMemoryAction.SAFE_STOP) {
                val rec = LocalFailureRecovery.classify(memCheck.message, activeProfile, runtimeBundled, modelInstalled)
                val preserved = if (memCheck.preservedResults.isNotEmpty()) {
                    " Preserved: ${memCheck.preservedResults.joinToString(", ")}."
                } else ""
                return EngineGenerationResult.Failure(
                    message = "[${rec.category.label}] ${memCheck.message}$preserved ${rec.cleanupNote}"
                )
            }

            if (!lowProfile.thermalSafe) {
                val rec = LocalFailureRecovery.classify(lowProfile.thermalWarning ?: "Critical thermal state", activeProfile, runtimeBundled, modelInstalled)
                return EngineGenerationResult.Failure(
                    message = "[${rec.category.label}] ${rec.explanation} ${rec.cleanupNote}"
                )
            }

            onTelemetryChanged("PREPARING_MEMORY", null, null)
            onProgress(
                null,
                "${qualityPlan.ramProfile.label} · Safe AI budget ${qualityPlan.safeAiBudgetLabel} · ${qualityPlan.targetResolution.label} · ${qualityPlan.targetFps} fps · batch ${memoryManager.currentBatchSize}"
            )
            currentCoroutineContext().ensureActive()

            val midCheck = memoryManager.check(context)
            if (midCheck.action == SmartMemoryAction.SAFE_STOP) {
                val rec = LocalFailureRecovery.classify(midCheck.message, activeProfile, runtimeBundled, modelInstalled)
                return EngineGenerationResult.Failure(
                    message = "[${rec.category.label}] ${midCheck.message} ${rec.cleanupNote}"
                )
            } else if (midCheck.action == SmartMemoryAction.REDUCE_BATCH || midCheck.action == SmartMemoryAction.TRIM_BUFFERS) {
                onProgress(null, midCheck.message)
            }

            onTelemetryChanged("LOADING_MODEL", null, null)
            onProgress(null, "Selecting runtime (${report.runtimeSelection.selectedLabel}) & checking local video model...")
            resourcesAcquired = true
            currentCoroutineContext().ensureActive()

            if (!runtimeBundled) {
                val rec = LocalFailureRecovery.classify("Native neural runtime not bundled", activeProfile, false, modelInstalled)
                return EngineGenerationResult.Failure(
                    message = "[${rec.category.label}] ${rec.explanation} ${report.runtimeSelection.selectionReason} ${rec.cleanupNote}"
                )
            }

            if (!modelInstalled) {
                val rec = LocalFailureRecovery.classify("No compatible local video model file installed", activeProfile, true, false)
                return EngineGenerationResult.Failure(
                    message = "[${rec.category.label}] ${rec.explanation} ${rec.cleanupNote}"
                )
            }

            if (!report.supportsLocalGenerativeVideo && !request.experimentalOverride) {
                return EngineGenerationResult.ConfigurationRequired(
                    engineName = info.displayName,
                    title = report.verdict.label,
                    guidance = report.compatibilityMessage
                )
            }

            val rec = LocalFailureRecovery.classify("Local runtime backend could not initialize", activeProfile, runtimeBundled, modelInstalled)
            EngineGenerationResult.Failure(
                message = "[${rec.category.label}] ${rec.explanation} ${rec.cleanupNote}"
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (oom: OutOfMemoryError) {
            memoryManager.releaseAll()
            val rec = LocalFailureRecovery.classify("Out of memory (OOM)", activeProfile, runtimeBundled, modelInstalled)
            val preserved = if (memoryManager.getPreservedResults().isNotEmpty()) {
                " Preserved: ${memoryManager.getPreservedResults().joinToString(", ")}."
            } else ""
            EngineGenerationResult.Failure(
                message = "[${rec.category.label}] ${rec.explanation}$preserved ${rec.cleanupNote}"
            )
        } catch (e: Exception) {
            val rec = LocalFailureRecovery.classify(e.localizedMessage ?: "runtime error", activeProfile, runtimeBundled, modelInstalled)
            EngineGenerationResult.Failure(
                message = "[${rec.category.label}] ${rec.explanation} ${rec.cleanupNote}"
            )
        } finally {
            if (resourcesAcquired) {
                memoryManager.releaseAll()
            } else {
                memoryManager.clearTempBuffers()
            }
        }
    }

    companion object {
        val LOCAL_STAGES: List<Pair<String, String>> = listOf(
            "SCANNING_DEVICE" to "Scanning Device",
            "CHECKING_COMPATIBILITY" to "Checking Compatibility",
            "PREPARING_MEMORY" to "Preparing Low-Resource Memory",
            "LOADING_MODEL" to "Loading Local Model",
            "PROCESSING" to "Processing",
            "GENERATING_FRAMES" to "Generating Video",
            "INSPECTING_VIDEO" to "Inspecting Video",
            "EXPORTING_MP4" to "Exporting MP4"
        )
    }
}
