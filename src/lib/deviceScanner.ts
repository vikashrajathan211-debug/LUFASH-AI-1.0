import {
  CompatibilityStatus,
  CompatibilityVerdict,
  DeviceCompatibilityReport,
  LocalRuntimeEvaluation,
  LocalVideoVerificationResult,
  PerformanceProfileId,
  ThermalBatterySnapshot,
  VideoCodecSupport,
} from "../types/studio";

const GIB = 1024 * 1024 * 1024;

function detectWebGLInfo(): { vendor: string; renderer: string } {
  try {
    const canvas = document.createElement("canvas");
    const gl =
      (canvas.getContext("webgl2") as WebGLRenderingContext | null) ||
      (canvas.getContext("webgl") as WebGLRenderingContext | null);
    if (!gl) return { vendor: "Unavailable", renderer: "WebGL not supported" };
    const debugExt = gl.getExtension("WEBGL_debug_renderer_info");
    if (debugExt) {
      const vendor = String(gl.getParameter(debugExt.UNMASKED_VENDOR_WEBGL) || "Unknown");
      const renderer = String(gl.getParameter(debugExt.UNMASKED_RENDERER_WEBGL) || "WebGL GPU");
      return { vendor, renderer };
    }
    return { vendor: "Standard WebGL", renderer: "Hardware-accelerated canvas" };
  } catch {
    return { vendor: "Unavailable", renderer: "Could not inspect GPU" };
  }
}

function detectCodecs(): VideoCodecSupport[] {
  const probe = document.createElement("video");
  const candidates: Array<{ label: string; mime: string }> = [
    { label: "H.264 / AVC", mime: 'video/mp4; codecs="avc1.42E01E"' },
    { label: "H.264 High (1080p)", mime: 'video/mp4; codecs="avc1.640028"' },
    { label: "H.265 / HEVC", mime: 'video/mp4; codecs="hvc1.1.6.L120.90"' },
    { label: "VP9", mime: 'video/webm; codecs="vp9"' },
    { label: "AV1", mime: 'video/mp4; codecs="av01.0.05M.08"' },
  ];
  return candidates.map((c) => {
    const res = probe.canPlayType(c.mime);
    const msOk =
      typeof MediaSource !== "undefined" && typeof MediaSource.isTypeSupported === "function"
        ? MediaSource.isTypeSupported(c.mime)
        : false;
    const isSupported = res === "probably" || res === "maybe" || msOk;
    return {
      label: c.label,
      mime: c.mime,
      isSupported,
      supports720p: isSupported,
      supports1080p: isSupported && (res === "probably" || msOk),
      supports4k:
        isSupported &&
        res === "probably" &&
        (c.label.includes("VP9") || c.label.includes("AV1") || c.label.includes("HEVC")),
      isHardwareAccelerated: isSupported && res === "probably",
    };
  });
}

async function detectBatteryAndThermal(): Promise<ThermalBatterySnapshot> {
  const nav = navigator as Navigator & {
    getBattery?: () => Promise<{ level: number; charging: boolean }>;
  };

  let batteryApiSupported = false;
  let batteryLevelPercent: number | null = null;
  let isCharging: boolean | null = null;
  let warning: string | null = null;

  if (typeof nav.getBattery === "function") {
    try {
      const bat = await nav.getBattery();
      batteryApiSupported = true;
      batteryLevelPercent = Math.round(bat.level * 100);
      isCharging = Boolean(bat.charging);
      if (batteryLevelPercent <= 20 && !isCharging) {
        warning = `Low battery (${batteryLevelPercent}%). Charge the device before attempting sustained local inference.`;
      }
    } catch {
      batteryApiSupported = false;
    }
  }

  return {
    batteryApiSupported,
    batteryLevelPercent,
    isCharging,
    thermalApiSupported: false,
    thermalStateLabel: "Not exposed by browser API (native Android ThermalManager required)",
    warning,
  };
}

function classifyScreen(width: number): string {
  if (width >= 1280) return "Desktop Wide";
  if (width >= 1024) return "Laptop / Tablet Landscape";
  if (width >= 768) return "Tablet";
  return "Compact Mobile";
}

function parseBrowserSummary(): { os: string; browser: string } {
  const ua = navigator.userAgent || "";
  const os = /Android/i.test(ua)
    ? "Android"
    : /iPhone|iPad|iPod/i.test(ua)
    ? "iOS"
    : /Windows/i.test(ua)
    ? "Windows"
    : /Mac OS X/i.test(ua)
    ? "macOS"
    : /Linux/i.test(ua)
    ? "Linux"
    : "Unknown OS";

  const browser = /Edg\//i.test(ua)
    ? "Microsoft Edge"
    : /Chrome\//i.test(ua)
    ? "Chromium / Chrome"
    : /Firefox\//i.test(ua)
    ? "Firefox"
    : /Safari\//i.test(ua)
    ? "Safari"
    : "Web Browser";

  return { os, browser };
}

function evaluateRuntimes(params: {
  webGpuSupported: boolean;
  webAssemblySupported: boolean;
  hasWebGl: boolean;
}): LocalRuntimeEvaluation[] {
  return [
    {
      id: "native_ggml_vulkan",
      label: "Native Android GGML / Vulkan",
      category: "NATIVE_ANDROID",
      status: "UNSUPPORTED",
      summary: "Not accessible from web browser",
      note: "Requires a native Android Kotlin/C++ host linking Vulkan drivers and quantized T2V/I2V weights.",
    },
    {
      id: "opencl_android",
      label: "OpenCL GPU Compute",
      category: "NATIVE_ANDROID",
      status: "UNSUPPORTED",
      summary: "Not accessible from web browser",
      note: "Vendor GPU name (Adreno/Mali) alone does not guarantee OpenCL compatibility.",
    },
    {
      id: "onnx_mobile",
      label: "ONNX Runtime Mobile (NNAPI / XNNPACK)",
      category: "NATIVE_ANDROID",
      status: "UNSUPPORTED",
      summary: "Native APK library not bundled",
      note: "Requires native Android AAR integration and verified ONNX video diffusion graphs.",
    },
    {
      id: "onnx_web",
      label: "ONNX Runtime Web (WebGPU / WASM)",
      category: "WEB_GPU",
      status: params.webGpuSupported ? "LIMITED" : "UNSUPPORTED",
      summary: params.webGpuSupported ? "WebGPU detected (runtime & weights not installed)" : "WebGPU unavailable",
      note: "No compatible browser-sized T2V/I2V video diffusion weights are installed in this app.",
    },
    {
      id: "webgpu_direct",
      label: "Direct WebGPU Compute",
      category: "WEB_GPU",
      status: params.webGpuSupported ? "LIMITED" : "UNSUPPORTED",
      summary: params.webGpuSupported ? "API available in browser" : "API unavailable",
      note: "Hardware shader support varies by device driver; not bundled with video model shaders.",
    },
    {
      id: "wasm_cpu",
      label: "WebAssembly Multi-Thread CPU",
      category: "WEB_CPU",
      status: params.webAssemblySupported ? "LIMITED" : "UNSUPPORTED",
      summary: params.webAssemblySupported ? "WASM available (no diffusion model loaded)" : "WASM unavailable",
      note: "Browser sandboxing limits memory headroom; unsuitable for unquantized video diffusion.",
    },
    {
      id: "webgl_probe",
      label: "WebGL Graphics Context",
      category: "WEB_GPU",
      status: params.hasWebGl ? "LIMITED" : "UNSUPPORTED",
      summary: params.hasWebGl ? "Detected for UI/diagnostics only" : "Unavailable",
      note: "WebGL alone is not a neural T2V/I2V diffusion inference runtime.",
    },
  ];
}

export async function scanDeviceCompatibility(): Promise<DeviceCompatibilityReport> {
  const now = Date.now();
  const { os, browser } = parseBrowserSummary();
  const nav = navigator as Navigator & {
    deviceMemory?: number;
    gpu?: unknown;
    connection?: { effectiveType?: string; type?: string };
  };

  const cpuCores = navigator.hardwareConcurrency || 0;
  const totalRamBytes = typeof nav.deviceMemory === "number" ? nav.deviceMemory * GIB : null;
  const webGpuSupported = Boolean(nav.gpu);
  const webAssemblySupported = typeof WebAssembly === "object";
  const { vendor: gpuVendor, renderer: gpuRenderer } = detectWebGLInfo();
  const hasWebGl = Boolean(gpuRenderer && !gpuRenderer.includes("not supported"));
  const codecs = detectCodecs();
  const supportedCodecCount = codecs.filter((c) => c.isSupported).length;
  const thermalBattery = await detectBatteryAndThermal();
  const runtimeEvaluations = evaluateRuntimes({
    webGpuSupported,
    webAssemblySupported,
    hasWebGl,
  });

  let totalStorageBytes: number | null = null;
  let availableStorageBytes: number | null = null;
  if (navigator.storage && typeof navigator.storage.estimate === "function") {
    try {
      const est = await navigator.storage.estimate();
      if (typeof est.quota === "number") totalStorageBytes = est.quota;
      if (typeof est.quota === "number" && typeof est.usage === "number") {
        availableStorageBytes = Math.max(0, est.quota - est.usage);
      }
    } catch {
      // Storage API restricted
    }
  }

  const width = window.innerWidth || window.screen.width;
  const height = window.innerHeight || window.screen.height;
  const dpr = window.devicePixelRatio || 1;
  const screenClassLabel = classifyScreen(width);

  const online = navigator.onLine;
  const connLabel = !online
    ? "Offline (local-only mode)"
    : nav.connection?.effectiveType
    ? `Online (${nav.connection.effectiveType.toUpperCase()})`
    : "Online";

  const safeAiBudgetBytes = totalRamBytes
    ? Math.max(512 * 1024 * 1024, Math.round(totalRamBytes * 0.45))
    : 1.5 * GIB;

  const recommendedProfile: PerformanceProfileId =
    totalRamBytes != null && totalRamBytes >= 6 * GIB && cpuCores >= 6
      ? "ENHANCED"
      : totalRamBytes != null && totalRamBytes >= 4 * GIB
      ? "BALANCED"
      : "LOW";

  const verdict: CompatibilityVerdict = webGpuSupported
    ? "EXPERIMENTAL_MODE"
    : "NOT_COMPATIBLE";
  const verdictLabel = webGpuSupported
    ? "RUNTIME & WEIGHTS MISSING (NO SERVER FALLBACK)"
    : "NOT COMPATIBLE — NO LOCAL RUNTIME BUNDLED";
  const compatibilityMessage =
    "Device capabilities were scanned locally without brand hardcoding (applies to OPPO, Samsung, OnePlus, Xiaomi, Redmi, Realme, Vivo, Motorola, Pixel, and other devices). Genuine on-device T2V/I2V requires a compiled neural video runtime and verified quantized weights — neither is bundled in this web client. No fake slideshow or server fallback will be used.";

  const memoryStatus: CompatibilityStatus =
    totalRamBytes == null
      ? "LIMITED"
      : totalRamBytes >= 6 * GIB
      ? "COMPATIBLE"
      : totalRamBytes >= 4 * GIB
      ? "LIMITED"
      : "UNSUPPORTED";

  const storageStatus: CompatibilityStatus =
    availableStorageBytes == null
      ? "LIMITED"
      : availableStorageBytes >= 3 * GIB
      ? "COMPATIBLE"
      : "LIMITED";

  const graphicsStatus: CompatibilityStatus = webGpuSupported
    ? "COMPATIBLE"
    : hasWebGl
    ? "LIMITED"
    : "UNSUPPORTED";

  const videoStatus: CompatibilityStatus =
    supportedCodecCount >= 2 ? "COMPATIBLE" : supportedCodecCount >= 1 ? "LIMITED" : "UNSUPPORTED";

  const adaptationsApplied: string[] = [
    "Server Engine is disabled — zero cloud APIs or hidden server fallbacks.",
    `Recommended starting profile: ${recommendedProfile} (RAM alone never guarantees compatibility).`,
    `Responsive crystal-glass layout adapted for ${screenClassLabel} (${width}×${height} @ ${dpr.toFixed(1)}x).`,
  ];
  if (window.matchMedia?.("(prefers-reduced-motion: reduce)").matches) {
    adaptationsApplied.push("Reduced motion preference detected — canvas animations minimized.");
  }

  const limitations: string[] = [
    "No genuine local neural T2V/I2V video diffusion runtime is bundled in this web client.",
    "Native Vulkan, OpenCL, ARM instruction flags (NEON/SVE), and Android ThermalManager APIs are inaccessible inside a web browser.",
    "Browser deviceMemory is capped (typically at 8 GB) for user privacy.",
    "Never assumes GPU acceleration merely from Mali/Adreno branding — runtime & shader checks are mandatory.",
  ];

  return {
    scannedAtMillis: now,
    overallCompatibility: {
      title: "Overall Local Engine Readiness",
      status: "UNSUPPORTED",
      summary: `${browser} on ${os} · Local Neural Video Runtime Missing`,
      detail:
        "All Lufash AI Mobile-Only UI controls, Prompt Intelligence, Model Manager (SHA-256 verification), and local MP4 verification work offline. Actual on-device T2V/I2V pixel diffusion cannot run until a compatible native/WebGPU video runtime and model weights are installed.",
    },
    deviceDetected: {
      title: "Device & CPU",
      status: cpuCores >= 4 ? "COMPATIBLE" : "LIMITED",
      summary: `${os} · ${cpuCores > 0 ? `${cpuCores} logical cores reported` : "Core count hidden"}`,
      detail: `Environment: ${browser} on ${os}. Exact ARM instruction flags (NEON/dot-prod/SVE) are not exposed by browser APIs.`,
    },
    platformCompatibility: {
      title: "Web Runtime & Native APIs",
      status: webAssemblySupported ? "LIMITED" : "UNSUPPORTED",
      summary: `WASM: ${webAssemblySupported ? "Yes" : "No"} · WebGPU: ${webGpuSupported ? "Yes" : "No"}`,
      detail: `Vulkan/OpenCL native access: Unavailable in browser · Crypto SHA-256: ${Boolean(window.crypto?.subtle) ? "Available" : "Unavailable"}.`,
    },
    screenCompatibility: {
      title: "Display & Viewport",
      status: "COMPATIBLE",
      summary: `${screenClassLabel} · ${width}×${height}`,
      detail: `Device pixel ratio: ${dpr.toFixed(2)}x · Preserves Lufash crystal-glass mobile & desktop layout.`,
    },
    memoryStatus: {
      title: "Reported RAM & Safe Budget",
      status: memoryStatus,
      summary:
        totalRamBytes != null
          ? `${(totalRamBytes / GIB).toFixed(1)} GB reported (browser cap may apply)`
          : "Hidden by browser privacy policy",
      detail: `Estimated safe AI ceiling (reserving OS headroom): ${(safeAiBudgetBytes / GIB).toFixed(2)} GB. Devices with 6 GB+ may be considered for Enhanced mode, but RAM alone never guarantees compatibility.`,
    },
    graphicsCompatibility: {
      title: "Graphics & GPU",
      status: graphicsStatus,
      summary: gpuRenderer,
      detail: `Vendor: ${gpuVendor} · WebGPU: ${webGpuSupported ? "Available" : "Unavailable"} · Native Vulkan/OpenCL: Not accessible in browser.`,
    },
    videoPlaybackCompatibility: {
      title: "Video Playback & Codecs",
      status: videoStatus,
      summary: `${supportedCodecCount} of ${codecs.length} video codecs playable`,
      detail: "Checked directly against HTMLVideoElement and MediaSource APIs for real local MP4 verification.",
    },
    storageStatus: {
      title: "Local Storage Quota",
      status: storageStatus,
      summary:
        availableStorageBytes != null
          ? `${(availableStorageBytes / GIB).toFixed(2)} GB estimated free`
          : "Quota unavailable",
      detail:
        totalStorageBytes != null
          ? `Estimated origin quota: ${(totalStorageBytes / GIB).toFixed(2)} GB (persistent local model storage requires user consent).`
          : "Browser did not expose storage estimate.",
    },
    thermalBattery,
    runtimeEvaluations,
    codecs,
    network: {
      isConnected: online,
      label: connLabel,
    },
    screenClassLabel,
    adaptationsApplied,
    limitations,
    raw: {
      deviceModel: `${os} (${browser})`,
      osVersion: os,
      browserSummary: browser,
      cpuCores,
      cpuInstructionSetsNote: "Not exposed to web browsers (requires native Android CPUInfo/NDK).",
      totalRamBytes,
      availableStorageBytes,
      totalStorageBytes,
      gpuVendor,
      gpuRenderer,
      webGpuSupported,
      webAssemblySupported,
      vulkanAccessible: false,
      openClAccessible: false,
      onnxRuntimeStatus: webAssemblySupported ? "WASM capable (diffusion runtime not bundled)" : "Unavailable",
      safeAiBudgetBytes,
      recommendedProfile,
      verdict,
      verdictLabel,
      compatibilityMessage,
    },
  };
}

/** Real browser-side MP4 / video verifier using HTMLVideoElement metadata decoding. */
export function verifyLocalVideoFile(
  file: File,
  expectedDurationSeconds?: number | null
): Promise<LocalVideoVerificationResult> {
  return new Promise((resolve) => {
    const objectUrl = URL.createObjectURL(file);
    const video = document.createElement("video");
    video.preload = "metadata";
    video.muted = true;

    const cleanup = () => {
      video.removeAttribute("src");
      video.load();
      URL.revokeObjectURL(objectUrl);
    };

    const timer = window.setTimeout(() => {
      cleanup();
      resolve({
        fileName: file.name,
        fileSizeBytes: file.size,
        mimeType: file.type || "unknown",
        playable: false,
        width: null,
        height: null,
        durationSeconds: null,
        expectedDurationSeconds: expectedDurationSeconds ?? null,
        durationMatches: null,
        warnings: [],
        error: "Timed out while decoding video metadata.",
      });
    }, 8000);

    video.onloadedmetadata = () => {
      window.clearTimeout(timer);
      const duration = Number.isFinite(video.duration) ? video.duration : null;
      const width = video.videoWidth || null;
      const height = video.videoHeight || null;
      const warnings: string[] = [];

      let durationMatches: boolean | null = null;
      if (expectedDurationSeconds != null && duration != null) {
        const diff = Math.abs(duration - expectedDurationSeconds);
        durationMatches = diff <= 0.35;
        if (!durationMatches) {
          warnings.push(
            `Actual duration (${duration.toFixed(2)}s) does not match requested ${expectedDurationSeconds}s.`
          );
        }
      }
      if (!width || !height) {
        warnings.push("Video track reported empty dimensions (may be audio-only or corrupted).");
      }

      cleanup();
      resolve({
        fileName: file.name,
        fileSizeBytes: file.size,
        mimeType: file.type || "unknown",
        playable: Boolean(width && height && duration != null && duration > 0),
        width,
        height,
        durationSeconds: duration,
        expectedDurationSeconds: expectedDurationSeconds ?? null,
        durationMatches,
        warnings,
        error: null,
      });
    };

    video.onerror = () => {
      window.clearTimeout(timer);
      cleanup();
      resolve({
        fileName: file.name,
        fileSizeBytes: file.size,
        mimeType: file.type || "unknown",
        playable: false,
        width: null,
        height: null,
        durationSeconds: null,
        expectedDurationSeconds: expectedDurationSeconds ?? null,
        durationMatches: null,
        warnings: [],
        error: "File could not be decoded as a playable video in this browser.",
      });
    };

    video.src = objectUrl;
  });
}
