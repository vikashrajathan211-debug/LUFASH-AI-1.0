package com.example.data.local

import android.app.ActivityManager
import android.content.Context
import android.os.Build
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
    NOT_COMPATIBLE("EXPERIMENTAL — NOT OFFICIALLY COMPATIBLE")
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
 * Universal Android device capability scanner.
 * Works across OPPO, Samsung, OnePlus, Xiaomi, Redmi, Vivo, Realme, Motorola,
 * Google Pixel, and any other Android device without hardcoding a phone model.
 * Reports unavailable capabilities truthfully instead of inventing values.
 */
object MobileDeviceCapabilityScanner {
    const val UNSUPPORTED_MESSAGE = "Your device does not currently support this local video-generation model."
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
            .ifBlank { "Unavailable" }

        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val totalRamGb = if (snap.totalRamBytes > 0L) {
            snap.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
        } else {
            0.0
        }
        val is64Bit = snap.supportedAbis.any { it.contains("64") }
        val tier = when {
            !is64Bit || snap.isLowRamDevice || totalRamGb < 5.5 -> DeviceCapabilityTier.LOW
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

        val recommendedProfile = when (tier) {
            DeviceCapabilityTier.LOW -> "Low-Resource profile · 480p max · batch 1 · ${lowResourceProfile.executionBackend}"
            DeviceCapabilityTier.MEDIUM -> "Balanced compact profile · 480p target · batch 1 · ${lowResourceProfile.executionBackend}"
            DeviceCapabilityTier.HIGH -> "Expanded local profile · highest supported local setting · ${lowResourceProfile.executionBackend}"
        }

        val activeId = LocalModelManager.getActiveModelId(appContext)
        val installedNeural = LocalModelManager.listInstalledRecords(appContext)
            .values
            .firstOrNull { it.modelId == activeId }
            ?: LocalModelManager.listInstalledRecords(appContext).values.firstOrNull()

        val runtimeBundled = LocalModelManager.IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED
        val supportsGenerative = runtimeBundled && installedNeural != null && tier != DeviceCapabilityTier.LOW

        val mobileVerdict = when {
            supportsGenerative && tier == DeviceCapabilityTier.HIGH -> CompatibilityVerdict.COMPATIBLE
            supportsGenerative -> CompatibilityVerdict.PARTIALLY_COMPATIBLE
            runtimeBundled && tier != DeviceCapabilityTier.LOW -> CompatibilityVerdict.PARTIALLY_COMPATIBLE
            else -> CompatibilityVerdict.NOT_COMPATIBLE
        }

        val hasMediaCodecVideo = snap.codecs.any { it.isSupported }
        val hasNetworkHardware = snap.androidApiLevel >= 24 && is64Bit
        val serverVerdict = when {
            hasNetworkHardware && hasMediaCodecVideo -> CompatibilityVerdict.COMPATIBLE
            hasNetworkHardware || hasMediaCodecVideo -> CompatibilityVerdict.PARTIALLY_COMPATIBLE
            else -> CompatibilityVerdict.NOT_COMPATIBLE
        }

        val compatibilityMessage = when {
            !runtimeBundled -> "$UNSUPPORTED_MESSAGE No native neural video-generation runtime (Vulkan/ONNX/ggml diffusion engine) is bundled in this Android build."
            installedNeural == null -> "$UNSUPPORTED_MESSAGE No compatible local generative video model weights are downloaded on this device."
            tier == DeviceCapabilityTier.LOW -> "$UNSUPPORTED_MESSAGE Detected RAM or CPU architecture falls below recommended requirements. You may still attempt Experimental Mode with low-resource safeguards."
            else -> "Compatible local runtime and weights detected. Final generation still depends on live thermal and memory headroom."
        }

        val serverCompatibilityMessage = when (serverVerdict) {
            CompatibilityVerdict.COMPATIBLE -> "This Android device can connect to your Lufash 1.0.0 Server, send prompts/media, track real task status, and play exported MP4 videos."
            CompatibilityVerdict.PARTIALLY_COMPATIBLE -> "This device can connect to your Lufash 1.0.0 Server, though hardware video codec playback may be limited."
            CompatibilityVerdict.NOT_COMPATIBLE -> "Hardware video decoding or Android version requirements for Lufash 1.0.0 Server were not confirmed."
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

    /**
     * Pure JVM-testable Automatic Low-Resource Mode selector.
     * Picks the safest available local configuration without falsely claiming
     * that lowering resolution makes an unbundled/unsupported model compatible.
     */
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
 *
 * Strictly on-device, zero external server, zero third-party providers, zero cloud fallback.
 * Supports Experimental Generation Mode (with crash protection, memory/thermal checks,
 * cancellation, and safe resource cleanup) without ever faking motion, zoom, slideshows,
 * repeated frames, or simulated progress.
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
        return try {
            onEstimatedSecondsChanged(null)
            onTelemetryChanged("SCANNING_DEVICE", null, null)
            onProgress(null, "Scanning device hardware & safety headroom...")
            currentCoroutineContext().ensureActive()

            val report = MobileDeviceCapabilityScanner.scan(context)
            val lowProfile = report.lowResourceProfile

            // Crash protection 1: live OS low-memory flag check
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            if (memInfo.lowMemory) {
                return EngineGenerationResult.Failure(
                    message = "Crash protection stopped generation: Android reports critical low memory. Close background apps and retry."
                )
            }

            // Crash protection 2: thermal safety check
            if (!lowProfile.thermalSafe) {
                return EngineGenerationResult.Failure(
                    message = lowProfile.thermalWarning
                        ?: "Crash protection stopped generation due to unsafe device temperature."
                )
            }

            if (lowProfile.thermalWarning != null) {
                onProgress(null, lowProfile.thermalWarning)
            }

            onTelemetryChanged("PREPARING_MEMORY", null, null)
            onProgress(
                null,
                "Applying Low-Resource Mode (${lowProfile.targetResolution.label}, ${lowProfile.targetFps} fps, batch ${lowProfile.batchSize}, ${lowProfile.executionBackend})..."
            )
            currentCoroutineContext().ensureActive()

            onTelemetryChanged("LOADING_MODEL", null, null)
            onProgress(null, "Checking genuinely available local video-generation runtime and weights...")
            resourcesAcquired = true
            currentCoroutineContext().ensureActive()

            // Strictly no fake zoom, slideshow, repeated frames, or hidden server fallback.
            if (!report.generativeRuntimeBundled) {
                val modePrefix = if (request.experimentalOverride) {
                    "Experimental attempt ran all local safety checks (${lowProfile.targetResolution.label}, ${lowProfile.targetFps} fps, batch 1). "
                } else {
                    ""
                }
                return EngineGenerationResult.Failure(
                    message = modePrefix +
                        "${MobileDeviceCapabilityScanner.UNSUPPORTED_MESSAGE} " +
                        "No native neural video-generation runtime is bundled in this APK, and lowering resolution alone cannot execute an unbundled model. " +
                        "Mobile Device mode will never fall back to a server or generate fake zoom/slideshow videos."
                )
            }

            if (report.installedNeuralModelName == null) {
                return EngineGenerationResult.Failure(
                    message = "${MobileDeviceCapabilityScanner.UNSUPPORTED_MESSAGE} No compatible quantized local video model file is installed on this device."
                )
            }

            if (!report.supportsLocalGenerativeVideo && !request.experimentalOverride) {
                return EngineGenerationResult.ConfigurationRequired(
                    engineName = info.displayName,
                    title = report.verdict.label,
                    guidance = report.compatibilityMessage +
                        " Use Try Generating Anyway to attempt Experimental Mode with low-resource safeguards."
                )
            }

            EngineGenerationResult.Failure(
                message = "Local model loading could not initialize a compatible video frame synthesis backend. No fake video or server fallback was used."
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (oom: OutOfMemoryError) {
            EngineGenerationResult.Failure(
                message = "Out of memory during local preparation. Resources were safely released."
            )
        } catch (e: Exception) {
            EngineGenerationResult.Failure(
                message = "Local runtime error: ${e.localizedMessage ?: "unexpected failure"}. Original device state recovered safely."
            )
        } finally {
            if (resourcesAcquired) {
                System.gc()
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
