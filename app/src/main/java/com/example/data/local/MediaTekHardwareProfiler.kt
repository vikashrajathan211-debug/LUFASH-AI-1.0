package com.example.data.local

import android.content.Context
import android.content.pm.PackageManager
import android.opengl.GLES20
import android.os.Build
import java.util.Locale
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface

enum class ChipsetVendor(val label: String) {
    MEDIATEK("MediaTek"),
    QUALCOMM("Qualcomm"),
    SAMSUNG("Samsung Exynos"),
    GOOGLE("Google Tensor"),
    UNISOC("Unisoc"),
    UNKNOWN("Other / Unknown")
}

enum class GpuFamily(val label: String) {
    ARM_MALI("ARM Mali"),
    QUALCOMM_ADRENO("Qualcomm Adreno"),
    POWERVR("Imagination PowerVR"),
    SAMSUNG_XCLIPSE("Samsung Xclipse"),
    SOFTWARE("Software / Emulator"),
    UNKNOWN("Unknown GPU")
}

enum class InferenceRuntimeKind(
    val displayName: String,
    val note: String
) {
    ANDROID_MEDIACODEC_HW(
        displayName = "Android MediaCodec (H.264 HW)",
        note = "Built-in hardware video encoder. Ready offline today for motion/keyframe MP4 rendering."
    ),
    GGML_VULKAN_MALI(
        displayName = "ggml / stable-diffusion.cpp (Vulkan)",
        note = "Best experimental path for quantized SD 1.5 + AnimateDiff on ARM Mali-G68 via Valhall Vulkan compute shaders."
    ),
    LITERT_NEUROPILOT(
        displayName = "Google LiteRT + MediaTek NeuroPilot",
        note = "Official MediaTek APU/NPU accelerator for vision, conditioning, and lightweight encoder sub-graphs (with Mali fallback)."
    ),
    EXECUTORCH_VULKAN(
        displayName = "Meta ExecuTorch (Vulkan + XNNPACK)",
        note = "Cross-platform PyTorch runtime targeting Mali Vulkan shaders; limited 3D temporal diffusion kernel coverage."
    ),
    ONNX_RUNTIME_VULKAN(
        displayName = "ONNX Runtime Mobile (Vulkan / NNAPI)",
        note = "General-purpose inference; generic Mali Vulkan kernels often suffer layout stalls or CPU fallback on video diffusion."
    ),
    QUALCOMM_QNN_HEXAGON(
        displayName = "Qualcomm QNN / Hexagon HTP",
        note = "Qualcomm Snapdragon ONLY — NOT compatible with MediaTek Dimensity 7050 or ARM Mali-G68."
    )
}

enum class RuntimeSupportStatus(val label: String) {
    READY_NOW("Ready Now"),
    COMPATIBLE_NEEDS_BUNDLE("Compatible (Not Bundled)"),
    EXPERIMENTAL("Experimental"),
    INCOMPATIBLE("Incompatible")
}

data class RuntimeCompatibilityRow(
    val runtime: InferenceRuntimeKind,
    val status: RuntimeSupportStatus,
    val reason: String
)

data class GpuHardwareInfo(
    val vendor: String,
    val renderer: String,
    val glVersion: String,
    val family: GpuFamily,
    val vulkanSupported: Boolean,
    val vulkanVersionLabel: String
)

data class MediaTekDeviceProfile(
    val manufacturer: String,
    val model: String,
    val socManufacturer: String,
    val socModel: String,
    val hardwareBoard: String,
    val chipsetVendor: ChipsetVendor,
    val gpu: GpuHardwareInfo,
    val isDimensity7050Class: Boolean,
    val isOppoF27ProPlusTarget: Boolean,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val safeAppMemoryBudgetBytes: Long,
    val is64Bit: Boolean,
    val apiLevel: Int,
    val runtimeMatrix: List<RuntimeCompatibilityRow>
) {
    val profileSummary: String
        get() = when {
            isOppoF27ProPlusTarget && isDimensity7050Class ->
                "Exact Target Match: OPPO F27 Pro+ 5G · Dimensity 7050 · ${gpu.renderer.ifBlank { gpu.family.label }}"
            isDimensity7050Class ->
                "MediaTek Dimensity 7050 (MT6877V) · ${gpu.renderer.ifBlank { gpu.family.label }}"
            chipsetVendor == ChipsetVendor.MEDIATEK ->
                "MediaTek SoC ($socModel) · ${gpu.renderer.ifBlank { gpu.family.label }}"
            chipsetVendor == ChipsetVendor.QUALCOMM ->
                "Qualcomm SoC detected (uses Adreno/QNN, not MediaTek NeuroPilot)"
            else ->
                "${manufacturer} ${model} · ${gpu.renderer.ifBlank { gpu.family.label }}"
        }
}

/**
 * Probes actual GPU renderer/vendor via a safe offscreen EGL10/GLES20 pbuffer context
 * and classifies SoC, Vulkan level, MediaTek vs Qualcomm compatibility, and real RAM budget.
 */
object MediaTekHardwareProfiler {
    // Reserve ~2.0 GB for Android 15 OS, SystemUI, MediaCodec buffers, and foreground app stability.
    private const val OS_SAFETY_RESERVE_BYTES: Long = 2L * 1024L * 1024L * 1024L
    private const val MIN_BUDGET_BYTES: Long = 256L * 1024L * 1024L

    fun inspect(
        context: Context,
        resources: DeviceResourceSnapshot = DeviceResourceMonitor.captureSnapshot(context)
    ): MediaTekDeviceProfile {
        val (glVendor, glRenderer, glVersion) = probeActualGlStrings()
        val pm = context.applicationContext.packageManager
        val vulkanVersionInt = readVulkanHardwareVersion(pm)
        val vulkanLabel = formatVulkanVersion(vulkanVersionInt)

        val socMfg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER.orEmpty()
        } else {
            ""
        }
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.orEmpty()
        } else {
            Build.HARDWARE.orEmpty()
        }

        val gpuFamily = classifyGpuFamily(glVendor, glRenderer)
        val chipsetVendor = classifyChipsetVendor(socMfg, socModel, Build.HARDWARE.orEmpty(), Build.BOARD.orEmpty())
        val isDimensity7050 = isDimensity7050Signature(socModel, Build.HARDWARE.orEmpty(), Build.BOARD.orEmpty())
        val isOppoTarget = Build.MANUFACTURER.orEmpty().contains("oppo", ignoreCase = true) &&
            (Build.MODEL.orEmpty().contains("CPH2643", ignoreCase = true) ||
                Build.MODEL.orEmpty().contains("F27 Pro", ignoreCase = true))

        val gpuInfo = GpuHardwareInfo(
            vendor = glVendor,
            renderer = glRenderer,
            glVersion = glVersion,
            family = gpuFamily,
            vulkanSupported = resources.hasVulkanSupport || vulkanVersionInt > 0,
            vulkanVersionLabel = vulkanLabel
        )

        val safeBudget = computeSafeAppMemoryBudget(resources.totalRamBytes, resources.availableRamBytes)
        val matrix = buildRuntimeMatrix(
            chipsetVendor = chipsetVendor,
            gpu = gpuInfo,
            resources = resources,
            safeBudgetBytes = safeBudget
        )

        return MediaTekDeviceProfile(
            manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "Android" },
            model = Build.MODEL.orEmpty().ifBlank { "Device" },
            socManufacturer = socMfg.ifBlank { chipsetVendor.label },
            socModel = socModel.ifBlank { Build.HARDWARE.orEmpty() },
            hardwareBoard = Build.BOARD.orEmpty(),
            chipsetVendor = chipsetVendor,
            gpu = gpuInfo,
            isDimensity7050Class = isDimensity7050,
            isOppoF27ProPlusTarget = isOppoTarget,
            totalRamBytes = resources.totalRamBytes,
            availableRamBytes = resources.availableRamBytes,
            safeAppMemoryBudgetBytes = safeBudget,
            is64Bit = resources.is64Bit,
            apiLevel = resources.apiLevel,
            runtimeMatrix = matrix
        )
    }

    /**
     * Pure evaluator so chipset/GPU classification rules are unit-testable on the JVM.
     */
    fun classifyChipsetVendor(
        socManufacturer: String,
        socModel: String,
        hardware: String,
        board: String
    ): ChipsetVendor {
        val all = "$socManufacturer $socModel $hardware $board".lowercase(Locale.US)
        return when {
            all.contains("mediatek") || all.contains("mt68") || all.contains("mt69") ||
                all.contains("dimensity") || all.contains("helio") -> ChipsetVendor.MEDIATEK
            all.contains("qualcomm") || all.contains("qcom") || all.contains("snapdragon") ||
                all.contains("sm8") || all.contains("sm7") || all.contains("sm6") -> ChipsetVendor.QUALCOMM
            all.contains("exynos") || all.contains("s5e") -> ChipsetVendor.SAMSUNG
            all.contains("tensor") || all.contains("gs1") || all.contains("gs2") -> ChipsetVendor.GOOGLE
            all.contains("unisoc") || all.contains("spreadtrum") -> ChipsetVendor.UNISOC
            else -> ChipsetVendor.UNKNOWN
        }
    }

    fun classifyGpuFamily(vendor: String, renderer: String): GpuFamily {
        val all = "$vendor $renderer".lowercase(Locale.US)
        return when {
            all.contains("mali") || (all.contains("arm") && !all.contains("swiftshader")) -> GpuFamily.ARM_MALI
            all.contains("adreno") || all.contains("qualcomm") -> GpuFamily.QUALCOMM_ADRENO
            all.contains("powervr") || all.contains("imagination") -> GpuFamily.POWERVR
            all.contains("xclipse") || all.contains("amd") -> GpuFamily.SAMSUNG_XCLIPSE
            all.contains("swiftshader") || all.contains("llvmpipe") || all.contains("android emulator") ->
                GpuFamily.SOFTWARE
            else -> GpuFamily.UNKNOWN
        }
    }

    fun isDimensity7050Signature(socModel: String, hardware: String, board: String): Boolean {
        val all = "$socModel $hardware $board".lowercase(Locale.US)
        return all.contains("mt6877") || all.contains("7050") || all.contains("dimensity 7050")
    }

    fun computeSafeAppMemoryBudget(totalRamBytes: Long, availableRamBytes: Long): Long {
        if (totalRamBytes <= 0L) return MIN_BUDGET_BYTES
        val fromAvail = if (availableRamBytes > 0L) {
            (availableRamBytes * 0.72).toLong()
        } else {
            (totalRamBytes - OS_SAFETY_RESERVE_BYTES).coerceAtLeast(MIN_BUDGET_BYTES)
        }
        val cappedByTotal = (totalRamBytes - OS_SAFETY_RESERVE_BYTES).coerceAtLeast(MIN_BUDGET_BYTES)
        return minOf(fromAvail, cappedByTotal).coerceAtLeast(MIN_BUDGET_BYTES)
    }

    fun buildRuntimeMatrix(
        chipsetVendor: ChipsetVendor,
        gpu: GpuHardwareInfo,
        resources: DeviceResourceSnapshot,
        safeBudgetBytes: Long
    ): List<RuntimeCompatibilityRow> {
        val canUseVulkan = gpu.vulkanSupported && resources.is64Bit
        val hasEnoughRamForSd15 = resources.totalRamBytes == 0L ||
            resources.totalRamBytes >= 6L * 1024L * 1024L * 1024L
        val qnnRow = if (chipsetVendor == ChipsetVendor.QUALCOMM || gpu.family == GpuFamily.QUALCOMM_ADRENO) {
            RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.QUALCOMM_QNN_HEXAGON,
                status = RuntimeSupportStatus.COMPATIBLE_NEEDS_BUNDLE,
                reason = "Snapdragon/Adreno detected; QNN requires bundling Qualcomm AI Engine SDK (not present in this build)."
            )
        } else {
            RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.QUALCOMM_QNN_HEXAGON,
                status = RuntimeSupportStatus.INCOMPATIBLE,
                reason = "Incompatible with ${chipsetVendor.label} / ${gpu.family.label}. Do not load Qualcomm QNN/Adreno models."
            )
        }

        val neuroPilotRow = when {
            chipsetVendor == ChipsetVendor.MEDIATEK && resources.nnapiAvailable ->
                RuntimeCompatibilityRow(
                    runtime = InferenceRuntimeKind.LITERT_NEUROPILOT,
                    status = RuntimeSupportStatus.COMPATIBLE_NEEDS_BUNDLE,
                    reason = "MediaTek NPU/APU path supported via LiteRT NeuroPilot Accelerator; ideal for encoders & vision blocks (not bundled in this APK)."
                )
            chipsetVendor == ChipsetVendor.MEDIATEK ->
                RuntimeCompatibilityRow(
                    runtime = InferenceRuntimeKind.LITERT_NEUROPILOT,
                    status = RuntimeSupportStatus.EXPERIMENTAL,
                    reason = "MediaTek SoC detected, but APU/NNAPI accelerator was not confirmed on this OS build."
                )
            else ->
                RuntimeCompatibilityRow(
                    runtime = InferenceRuntimeKind.LITERT_NEUROPILOT,
                    status = RuntimeSupportStatus.INCOMPATIBLE,
                    reason = "NeuroPilot targets MediaTek Dimensity/Helio APU hardware only."
                )
        }

        val ggmlRow = when {
            !resources.is64Bit -> RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.GGML_VULKAN_MALI,
                status = RuntimeSupportStatus.INCOMPATIBLE,
                reason = "Requires a 64-bit (arm64-v8a) device."
            )
            !canUseVulkan -> RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.GGML_VULKAN_MALI,
                status = RuntimeSupportStatus.INCOMPATIBLE,
                reason = "Vulkan compute support was not reported on this device."
            )
            !hasEnoughRamForSd15 -> RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.GGML_VULKAN_MALI,
                status = RuntimeSupportStatus.INCOMPATIBLE,
                reason = "Needs at least 6 GB total RAM for quantized Q4_K_M video diffusion."
            )
            else -> RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.GGML_VULKAN_MALI,
                status = RuntimeSupportStatus.COMPATIBLE_NEEDS_BUNDLE,
                reason = "Best experimental neural runtime for Mali-G68 MC4 (${gpu.vulkanVersionLabel}). Requires NDK C++ Vulkan build bundled in APK (low-res latent only; ~${safeBudgetBytes / (1024 * 1024)} MB app budget)."
            )
        }

        return listOf(
            RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.ANDROID_MEDIACODEC_HW,
                status = if (resources.encoderInfo.supportsAvcEncoding) {
                    RuntimeSupportStatus.READY_NOW
                } else {
                    RuntimeSupportStatus.INCOMPATIBLE
                },
                reason = if (resources.encoderInfo.supportsAvcEncoding) {
                    "Active offline encoder: ${resources.encoderLabel}. Exports real MP4 files directly on-device."
                } else {
                    "No H.264/AVC encoder detected."
                }
            ),
            ggmlRow,
            neuroPilotRow,
            RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.EXECUTORCH_VULKAN,
                status = if (canUseVulkan) RuntimeSupportStatus.EXPERIMENTAL else RuntimeSupportStatus.INCOMPATIBLE,
                reason = if (canUseVulkan) {
                    "Supports basic Vulkan shaders on Mali-G68, but temporal 3D video diffusion ops may fall back to CPU."
                } else {
                    "Requires 64-bit ABI and Vulkan support."
                }
            ),
            RuntimeCompatibilityRow(
                runtime = InferenceRuntimeKind.ONNX_RUNTIME_VULKAN,
                status = if (canUseVulkan) RuntimeSupportStatus.EXPERIMENTAL else RuntimeSupportStatus.INCOMPATIBLE,
                reason = if (canUseVulkan) {
                    "Works for image encoders/depth maps; heavy video diffusion suffers NCHW/NHWC stalls on Mali-G68."
                } else {
                    "Requires 64-bit ABI and Vulkan support."
                }
            ),
            qnnRow
        )
    }

    private fun readVulkanHardwareVersion(pm: PackageManager): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                val info = pm.systemAvailableFeatures
                    .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
                info?.version ?: 0
            }.getOrDefault(0)
        } else {
            0
        }
    }

    private fun formatVulkanVersion(version: Int): String {
        if (version <= 0) return "Unavailable"
        val major = (version shr 22) and 0x7F
        val minor = (version shr 12) and 0x3FF
        return "Vulkan $major.$minor"
    }

    /**
     * Creates a minimal 1×1 EGL pbuffer surface to query real GL_VENDOR / GL_RENDERER
     * (e.g., "ARM" / "Mali-G68 MC4") safely without affecting the UI surface.
     */
    private fun probeActualGlStrings(): Triple<String, String, String> {
        return runCatching {
            val egl = EGLContext.getEGL() as EGL10
            val display: EGLDisplay = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (display == EGL10.EGL_NO_DISPLAY) return@runCatching Triple("", "Unavailable", "")
            val version = IntArray(2)
            if (!egl.eglInitialize(display, version)) return@runCatching Triple("", "Unavailable", "")

            val configSpec = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (!egl.eglChooseConfig(display, configSpec, configs, 1, numConfig) || numConfig[0] == 0) {
                egl.eglTerminate(display)
                return@runCatching Triple("", "Unavailable", "")
            }
            val config = configs[0] ?: run {
                egl.eglTerminate(display)
                return@runCatching Triple("", "Unavailable", "")
            }
            val ctxAttribs = intArrayOf(0x3098, 2, EGL10.EGL_NONE) // EGL_CONTEXT_CLIENT_VERSION
            val context = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, ctxAttribs)
            val surfaceAttribs = intArrayOf(EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE)
            val surface: EGLSurface = egl.eglCreatePbufferSurface(display, config, surfaceAttribs)
            if (context == EGL10.EGL_NO_CONTEXT || surface == EGL10.EGL_NO_SURFACE) {
                egl.eglTerminate(display)
                return@runCatching Triple("", "Unavailable", "")
            }
            egl.eglMakeCurrent(display, surface, surface, context)
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR).orEmpty()
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty()
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
            egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
            egl.eglDestroySurface(display, surface)
            egl.eglDestroyContext(display, context)
            egl.eglTerminate(display)
            Triple(vendor, renderer, glVersion)
        }.getOrElse {
            Triple("", "Probe unavailable", "")
        }
    }
}
