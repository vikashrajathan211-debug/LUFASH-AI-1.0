import {
  CountryDialCode,
  GenerationModeId,
  GenerationModeMeta,
  LocalVideoModelSpec,
  PerformanceProfileSpec,
  PipelineStageMeta,
  VerifiedVideoModelSpec,
} from "../types/studio";

/** Mobile-Only development phase flag: Server Engine is strictly disabled. */
export const MOBILE_ONLY_PHASE = true;

export const ENGINE_SERVER_ID = "lufash_server";
export const ENGINE_MOBILE_ID = "lufash_mobile";
export const MAX_REFERENCE_IMAGES = 5;
export const ALL_DURATION_CHOICES = [5, 6, 8, 10];

export const PIPELINE_STAGES: PipelineStageMeta[] = [
  { id: "CHECKING_DEVICE", order: 1, label: "Checking device" },
  { id: "LOADING_MODEL", order: 2, label: "Loading local model" },
  { id: "PREPARING_INPUT", order: 3, label: "Preparing prompt or reference image" },
  { id: "RUNNING_INFERENCE", order: 4, label: "Running AI inference" },
  { id: "GENERATING_FRAMES", order: 5, label: "Generating video frames" },
  { id: "ENCODING_MP4", order: 6, label: "Encoding MP4" },
  { id: "VERIFYING_OUTPUT", order: 7, label: "Verifying output" },
  { id: "SAVING_VIDEO", order: 8, label: "Saving video" },
];

const GIB = 1024 * 1024 * 1024;
const MIB = 1024 * 1024;

export const PERFORMANCE_PROFILES: PerformanceProfileSpec[] = [
  {
    id: "LOW",
    label: "LOW",
    shortNote: "Lightweight & safest memory footprint",
    recommendedMinRamBytes: 4 * GIB,
    targetResolution: "480p",
    targetDurationSeconds: 5,
    detail:
      "Targets compact INT4 quantized models and smaller frame batches to protect system stability and battery.",
  },
  {
    id: "BALANCED",
    label: "BALANCED",
    shortNote: "Balanced quality and safe thermal load",
    recommendedMinRamBytes: 6 * GIB,
    targetResolution: "480p",
    targetDurationSeconds: 5,
    detail:
      "Uses multi-threaded CPU/GPU execution where the actual runtime supports it, leaving OS headroom free.",
  },
  {
    id: "ENHANCED",
    label: "ENHANCED",
    shortNote: "Higher-quality target (6 GB+ considered)",
    recommendedMinRamBytes: 6 * GIB,
    targetResolution: "720p",
    targetDurationSeconds: 6,
    detail:
      "Devices with 6 GB+ RAM may be considered for Enhanced mode, but RAM alone never guarantees compatibility or higher video quality.",
  },
];

export const GENERATION_MODES: GenerationModeMeta[] = [
  {
    id: "TEXT_TO_VIDEO",
    title: "Text to Video",
    shortTitle: "Text to Video",
    subtitle: "Generate genuine temporal video frames locally from your scene prompt",
    badge: "T2V",
    supportsFirstFrame: false,
    requiresFirstFrame: false,
    supportsLastFrame: false,
    requiresLastFrame: false,
    supportsReferenceImages: false,
    requiresReferenceImages: false,
  },
  {
    id: "IMAGE_TO_VIDEO",
    title: "Image to Video",
    shortTitle: "Image to Video",
    subtitle: "Animate a reference image with genuine subject motion — no still-image zoom",
    badge: "I2V",
    supportsFirstFrame: true,
    requiresFirstFrame: true,
    supportsLastFrame: false,
    requiresLastFrame: false,
    supportsReferenceImages: false,
    requiresReferenceImages: false,
  },
  {
    id: "REFERENCE_TO_VIDEO",
    title: "Omni Reference",
    shortTitle: "Omni Reference",
    subtitle: "Combine multiple reference images when supported by the active local model",
    badge: "OMNI",
    supportsFirstFrame: false,
    requiresFirstFrame: false,
    supportsLastFrame: false,
    requiresLastFrame: false,
    supportsReferenceImages: true,
    requiresReferenceImages: true,
  },
  {
    id: "FIRST_LAST_FRAME",
    title: "First Frame / Last Frame",
    shortTitle: "First / Last Frame",
    subtitle: "Only enabled when the selected local model natively supports keyframe conditioning",
    badge: "KEYFRAMES",
    supportsFirstFrame: true,
    requiresFirstFrame: true,
    supportsLastFrame: true,
    requiresLastFrame: true,
    supportsReferenceImages: false,
    requiresReferenceImages: false,
  },
  {
    id: "CHARACTER_REFERENCE",
    title: "Character Reference",
    shortTitle: "Character Reference",
    subtitle: "Preserve subject identity, clothing, and proportions where supported by the model",
    badge: "IDENTITY",
    supportsFirstFrame: false,
    requiresFirstFrame: false,
    supportsLastFrame: false,
    requiresLastFrame: false,
    supportsReferenceImages: true,
    requiresReferenceImages: true,
  },
];

export function getModeMeta(id: GenerationModeId): GenerationModeMeta {
  return GENERATION_MODES.find((m) => m.id === id) ?? GENERATION_MODES[0];
}

export const MOTION_AND_OPTICS_PRESETS = {
  apertureLooks: [
    "T1.4 ultra-shallow depth of field",
    "T2.0 shallow cinematic bokeh",
    "T2.8 balanced subject separation",
    "T4.0 crisp medium depth",
    "T8.0 deep focus sharpness",
  ],
  focusBehaviors: [
    "Locked focus on subject",
    "Smooth rack focus foreground to subject",
    "Smooth rack focus subject to background",
    "Continuous tracking autofocus feel",
    "Deep hyperfocal focus",
  ],
  framingPresets: [
    "Extreme close-up",
    "Close-up portrait",
    "Medium shot",
    "Wide establishing shot",
    "Low-angle heroic framing",
    "Over-the-shoulder",
    "Symmetrical center framing",
    "Rule of thirds cinematic balance",
  ],
};

export const VIDEO_MODELS: VerifiedVideoModelSpec[] = [
  {
    id: ENGINE_MOBILE_ID,
    provider: "lufash_mobile",
    displayName: "LUFASH 1.0.0 — MOBILE DEVICE",
    shortName: "MOBILE DEVICE",
    description:
      "Mobile-only local engine targeting real on-device Text-to-Video and Image-to-Video inference. Zero server fallback, zero cloud APIs, zero fake slideshow animations.",
    requiredEnvKeys: [],
    supportedModes: ["TEXT_TO_VIDEO", "IMAGE_TO_VIDEO"],
    supportedDurations: [5, 6],
    defaultDuration: 5,
    supportedResolutions: ["480p"],
    supportedAspectRatios: ["16:9", "9:16", "1:1"],
    fps: 24,
    maxReferenceImages: 0,
    supportsFirstLastFrame: false,
    supportsNativeAudio: false,
    supportsLipSync: false,
    supportsCharacterConsistency: false,
    supportsCameraControl: false,
    supportsEnvironmentalMotion: false,
    supportsCancel: true,
    supportsProgressPercent: false,
    isOnDevice: true,
    limitations: [
      "Requires a verified local neural video model AND a compiled compatible runtime (native Android GGML/Vulkan, ONNX Runtime Mobile, or supported WebGPU runtime).",
      "No server fallback is permitted during the Mobile-Only phase.",
      "Never outputs still-image zooms, pans, or slideshows in place of real video generation.",
    ],
  },
  {
    id: ENGINE_SERVER_ID,
    provider: "lufash_server",
    displayName: "LUFASH 1.0.0 — SERVER",
    shortName: "SERVER (DISABLED)",
    description:
      "Disabled during the Mobile-Only development phase. All inference must execute locally on-device with zero cloud or server fallback.",
    requiredEnvKeys: ["GPU_SERVER_URL"],
    supportedModes: [
      "TEXT_TO_VIDEO",
      "IMAGE_TO_VIDEO",
      "FIRST_LAST_FRAME",
      "REFERENCE_TO_VIDEO",
      "CHARACTER_REFERENCE",
    ],
    supportedDurations: [5, 6, 8, 10],
    defaultDuration: 5,
    supportedResolutions: ["480p", "720p", "1080p"],
    supportedAspectRatios: ["16:9", "9:16", "1:1"],
    fps: 24,
    maxReferenceImages: 5,
    supportsFirstLastFrame: true,
    supportsNativeAudio: false,
    supportsLipSync: false,
    supportsCharacterConsistency: true,
    supportsCameraControl: true,
    supportsEnvironmentalMotion: true,
    supportsCancel: true,
    supportsProgressPercent: true,
    isOnDevice: false,
    disabledInCurrentPhase: true,
    limitations: ["Disabled during the Mobile-Only phase."],
  },
];

export function findVideoModel(id: string): VerifiedVideoModelSpec {
  if (MOBILE_ONLY_PHASE && id === ENGINE_SERVER_ID) {
    return VIDEO_MODELS[0];
  }
  return VIDEO_MODELS.find((m) => m.id === id) ?? VIDEO_MODELS[0];
}

export const LOCAL_MODEL_CATALOG: LocalVideoModelSpec[] = [
  {
    id: "sd15_animatediff_q4_vulkan",
    displayName: "SD 1.5 Q4_K_M + AnimateDiff",
    family: "UNet + Temporal Motion",
    architecture: "Latent UNet 1.5 + AnimateDiff Motion Module",
    format: "GGUF (INT4 Q4_K_M)",
    description:
      "Most compact neural video candidate for 64-bit devices with Vulkan/WebGPU acceleration and sufficient free RAM. Uses tiled VAE decoding to lower peak memory spikes.",
    license: "CreativeML Open RAIL-M / Apache-2.0",
    sizeBytes: Math.round(1.6 * GIB),
    minRamBytes: 6 * GIB,
    minFreeStorageBytes: 3 * GIB,
    requires64Bit: true,
    requiresVulkan: true,
    supportedModes: ["TEXT_TO_VIDEO", "IMAGE_TO_VIDEO"],
    supportedDurations: [5, 6],
    supportedResolutions: ["480p"],
    supportsFirstLastFrame: false,
    supportsCharacterReference: false,
    recommendedRuntime: "Native GGML Vulkan / Experimental WebGPU",
    cpuCompatibilityNote: "Multi-threaded CPU execution is feasible in native hosts but very slow (tens of minutes per clip).",
    gpuCompatibilityNote: "Requires verified Vulkan 1.1+ driver or WebGPU shader support; GPU model name alone does not guarantee compatibility.",
    targetOutputHint: "Low-res latent (384×256–512×320); NOT native 720p/1080p",
    isBuiltIn: false,
    supportedExtensions: ["gguf", "ckpt", "safetensors", "bin"],
    runtimeNote: "Not installed — requires both downloaded weights and a compiled neural diffusion runtime.",
  },
  {
    id: "svd_xt_mobile_q4",
    displayName: "Stable Video Diffusion XT (Q4 Target)",
    family: "SVD-XT Latent Diffusion",
    architecture: "3D Temporal UNet (Image-Conditioned)",
    format: "GGUF / ONNX (INT4)",
    description:
      "Image-to-Video latent diffusion model with heavy 3D temporal attention buffers. Best suited for 12 GB+ unified RAM devices.",
    license: "Stability Community License",
    sizeBytes: Math.round(4.2 * GIB),
    minRamBytes: 12 * GIB,
    minFreeStorageBytes: 7 * GIB,
    requires64Bit: true,
    requiresVulkan: true,
    supportedModes: ["IMAGE_TO_VIDEO"],
    supportedDurations: [5],
    supportedResolutions: ["480p"],
    supportsFirstLastFrame: false,
    supportsCharacterReference: false,
    recommendedRuntime: "Native Vulkan / ONNX Runtime Mobile (not bundled)",
    cpuCompatibilityNote: "High OOM risk on 6–8 GB devices during 3D attention passes.",
    gpuCompatibilityNote: "Requires FP16/INT4 Vulkan shader support and large contiguous GPU allocations.",
    targetOutputHint: "Image-to-Video only; high memory footprint on phones",
    isBuiltIn: false,
    supportedExtensions: ["gguf", "onnx", "safetensors", "bin"],
    runtimeNote: "Not installed — requires 12 GB+ RAM and a compiled native diffusion runtime.",
  },
  {
    id: "wan_2_1_t2v_1_3b_q4",
    displayName: "Wan 2.1 1.3B (Q4 Target)",
    family: "Wan / Diffusion Transformer",
    architecture: "DiT 1.3B + T5 Text Encoder",
    format: "GGUF / ONNX (INT4)",
    description:
      "Open-weight compact Text-to-Video & Image-to-Video DiT. Even quantized, the T5 text encoder and temporal activations exceed typical free RAM on 8 GB mobile devices.",
    license: "Apache-2.0",
    sizeBytes: Math.round(9.5 * GIB),
    minRamBytes: 12 * GIB,
    minFreeStorageBytes: 12 * GIB,
    requires64Bit: true,
    requiresVulkan: true,
    supportedModes: ["TEXT_TO_VIDEO", "IMAGE_TO_VIDEO"],
    supportedDurations: [5, 6],
    supportedResolutions: ["480p"],
    supportsFirstLastFrame: false,
    supportsCharacterReference: false,
    recommendedRuntime: "Native GGML Vulkan (not bundled)",
    cpuCompatibilityNote: "Typically exceeds OS per-process memory cap on 6–8 GB Android phones.",
    gpuCompatibilityNote: "Requires 64-bit Vulkan compute with high VRAM/shared-memory headroom.",
    targetOutputHint: "12 GB+ RAM target; long generation times (60–90+ min on mobile)",
    isBuiltIn: false,
    supportedExtensions: ["gguf", "onnx", "safetensors", "bin"],
    runtimeNote: "Not installed — requires 12 GB+ RAM and a compiled native diffusion runtime.",
  },
  {
    id: "ltx_video_2b_int4",
    displayName: "LTX-Video 2B (DiT)",
    family: "Lightricks LTX",
    architecture: "Diffusion Transformer 2B (Keyframe-Capable)",
    format: "GGUF / SafeTensors (INT4)",
    description:
      "High-parameter Diffusion Transformer capable of First/Last Frame conditioning on desktop GPUs. Typically requires ~24–32 GB system/VRAM.",
    license: "Apache-2.0",
    sizeBytes: 6 * GIB,
    minRamBytes: 24 * GIB,
    minFreeStorageBytes: 10 * GIB,
    requires64Bit: true,
    requiresVulkan: true,
    supportedModes: ["TEXT_TO_VIDEO", "IMAGE_TO_VIDEO", "FIRST_LAST_FRAME"],
    supportedDurations: [5, 6],
    supportedResolutions: ["480p", "720p"],
    supportsFirstLastFrame: true,
    supportsCharacterReference: false,
    recommendedRuntime: "Desktop Vulkan / CUDA (exceeds mobile devices)",
    cpuCompatibilityNote: "Incompatible with mobile RAM budgets.",
    gpuCompatibilityNote: "Requires desktop-class GPU VRAM.",
    targetOutputHint: "Desktop-only (24 GB+ RAM); First/Last Frame shown only when supported",
    isBuiltIn: false,
    supportedExtensions: ["gguf", "onnx", "safetensors", "bin"],
    runtimeNote: "Not installed — exceeds typical mobile hardware limits.",
  },
];

export function findLocalModel(id: string): LocalVideoModelSpec {
  return LOCAL_MODEL_CATALOG.find((m) => m.id === id) ?? LOCAL_MODEL_CATALOG[0];
}

export const SUPPORTED_COUNTRY_CODES: CountryDialCode[] = [
  { isoCode: "IN", name: "India", dialCode: "+91", minDigits: 10, maxDigits: 10 },
  { isoCode: "US", name: "United States", dialCode: "+1", minDigits: 10, maxDigits: 10 },
  { isoCode: "GB", name: "United Kingdom", dialCode: "+44", minDigits: 10, maxDigits: 11 },
  { isoCode: "AE", name: "UAE", dialCode: "+971", minDigits: 9, maxDigits: 9 },
  { isoCode: "SG", name: "Singapore", dialCode: "+65", minDigits: 8, maxDigits: 8 },
  { isoCode: "AU", name: "Australia", dialCode: "+61", minDigits: 9, maxDigits: 9 },
  { isoCode: "DE", name: "Germany", dialCode: "+49", minDigits: 10, maxDigits: 11 },
  { isoCode: "JP", name: "Japan", dialCode: "+81", minDigits: 10, maxDigits: 10 },
];

export function formatBytes(bytes: number | null | undefined): string {
  if (bytes == null || !Number.isFinite(bytes) || bytes < 0) return "Unavailable";
  if (bytes === 0) return "0 B";
  const units = ["B", "KB", "MB", "GB", "TB"];
  const idx = Math.min(units.length - 1, Math.floor(Math.log(bytes) / Math.log(1024)));
  const val = bytes / Math.pow(1024, idx);
  return `${val >= 100 || idx === 0 ? val.toFixed(0) : val.toFixed(1)} ${units[idx]}`;
}
