export type GenerationModeId =
  | "TEXT_TO_VIDEO"
  | "IMAGE_TO_VIDEO"
  | "REFERENCE_TO_VIDEO"
  | "FIRST_LAST_FRAME"
  | "CHARACTER_REFERENCE";

export type PerformanceProfileId = "LOW" | "BALANCED" | "ENHANCED";

export type PipelineStageId =
  | "CHECKING_DEVICE"
  | "LOADING_MODEL"
  | "PREPARING_INPUT"
  | "RUNNING_INFERENCE"
  | "GENERATING_FRAMES"
  | "ENCODING_MP4"
  | "VERIFYING_OUTPUT"
  | "SAVING_VIDEO";

export interface PipelineStageMeta {
  id: PipelineStageId;
  order: number;
  label: string;
}

export interface GenerationModeMeta {
  id: GenerationModeId;
  title: string;
  shortTitle: string;
  subtitle: string;
  badge: string;
  supportsFirstFrame: boolean;
  requiresFirstFrame: boolean;
  supportsLastFrame: boolean;
  requiresLastFrame: boolean;
  supportsReferenceImages: boolean;
  requiresReferenceImages: boolean;
}

export type VideoAspectRatio = "16:9" | "9:16" | "1:1";
export type VideoResolution = "480p" | "720p" | "1080p" | "4k";
export type VideoQuality = "STANDARD" | "CINEMATIC" | "ULTRA";
export type JobStatus =
  | "WAITING"
  | "QUEUED"
  | "PROCESSING"
  | "COMPLETED"
  | "FAILED"
  | "CANCELLED";

export type ReferenceRole = "CHARACTER" | "ASSET" | "STYLE";
export type ReferenceUploadStatus = "IDLE" | "UPLOADING" | "UPLOADED" | "FAILED";

export interface ReferenceImageItem {
  id: string;
  dataUrl: string;
  name: string;
  mimeType: string;
  role: ReferenceRole;
  uploadStatus: ReferenceUploadStatus;
  uploadId?: string;
  uploadError?: string | null;
}

export interface ModeDraftState {
  prompt: string;
  negativePrompt: string;
  firstFrameDataUrl: string | null;
  firstFrameName: string | null;
  firstFrameMimeType: string | null;
  lastFrameDataUrl: string | null;
  lastFrameName: string | null;
  lastFrameMimeType: string | null;
  referenceImages: ReferenceImageItem[];
}

export interface CinemaLensPreset {
  mm: string;
  label: string;
  description: string;
  fovDegrees: number;
}

export interface CinemaLensGear {
  id: string;
  brand: string;
  model: string;
  photographedLabel: string;
  primaryFocalMm: number;
  availableFocalLengthsMm: number[];
  tStopLabel: string;
  formatLabel: string;
  photoUrl: string | null;
  sourceAttribution: string;
  darkPhotoBackdrop?: boolean;
}

export interface CinemaCameraGear {
  id: string;
  brand: string;
  model: string;
  sensorSummary: string;
  photoUrl: string | null;
  sourceAttribution: string;
  darkPhotoBackdrop?: boolean;
}

export interface VerifiedVideoModelSpec {
  id: string;
  provider: string;
  displayName: string;
  shortName: string;
  description: string;
  requiredEnvKeys: string[];
  supportedModes: GenerationModeId[];
  supportedDurations: number[];
  defaultDuration: number;
  supportedResolutions: VideoResolution[];
  supportedAspectRatios: VideoAspectRatio[];
  fps: number;
  maxReferenceImages: number;
  supportsFirstLastFrame: boolean;
  supportsNativeAudio: boolean;
  supportsLipSync: boolean;
  supportsCharacterConsistency: boolean;
  supportsCameraControl: boolean;
  supportsEnvironmentalMotion: boolean;
  supportsCancel: boolean;
  supportsProgressPercent: boolean;
  isOnDevice: boolean;
  disabledInCurrentPhase?: boolean;
  limitations: string[];
}

export interface PerformanceProfileSpec {
  id: PerformanceProfileId;
  label: string;
  shortNote: string;
  recommendedMinRamBytes: number;
  targetResolution: VideoResolution;
  targetDurationSeconds: number;
  detail: string;
}

export interface GenerationCheckpoint {
  id: string;
  mode: GenerationModeId;
  prompt: string;
  negativePrompt: string;
  durationSeconds: number;
  aspectRatio: VideoAspectRatio;
  resolution: VideoResolution;
  profile: PerformanceProfileId;
  modelId: string;
  longGenerationMode: boolean;
  lastStage: PipelineStageId;
  status: "STOPPED" | "BLOCKED_NO_RUNTIME" | "CANCELLED";
  reason: string;
  savedAtMillis: number;
}

export type SessionMode =
  | { kind: "loading" }
  | { kind: "guest"; guestId: string; guestToken?: string }
  | {
      kind: "authenticated";
      uid: string;
      displayName: string;
      email: string;
      photoUrl?: string | null;
      phoneNumber: string;
      isAdmin: boolean;
      adminName: string;
      authMethod: string;
      token?: string;
    };

export interface VideoCreation {
  id: string;
  userId: string;
  title: string;
  prompt: string;
  negativePrompt: string;
  mode: GenerationModeId;
  durationSeconds: number;
  aspectRatio: VideoAspectRatio;
  resolution: VideoResolution;
  quality: VideoQuality;
  engineName: string;
  videoUrl: string;
  localFileName: string;
  thumbnailUrl: string;
  cameraMovement: string;
  lightingStyle: string;
  providerTaskId?: string;
  verifiedDurationSeconds?: number | null;
  verifiedDurationMatches?: boolean | null;
  verifiedWidth?: number | null;
  verifiedHeight?: number | null;
  verifiedFps?: number | null;
  verifiedHasAudio?: boolean | null;
  temporalMotionScore?: number | null;
  likelyStaticOrZoomOnly?: boolean | null;
  qualityWarnings?: string[];
  createdAt: string;
  updatedAt: string;
}

export interface VideoGenerationJob {
  id: string;
  userId: string;
  mode: GenerationModeId;
  prompt: string;
  durationSeconds: number;
  aspectRatio: VideoAspectRatio;
  resolution: VideoResolution;
  quality: VideoQuality;
  engineName: string;
  status: JobStatus;
  stage?: string;
  progress: number;
  progressPercent?: number | null;
  estimatedRemainingSeconds?: number | null;
  operationName: string;
  providerTaskId?: string;
  videoUrl: string;
  errorMessage: string;
  createdAt: string;
  updatedAt: string;
}

export type GenerationUiState =
  | { kind: "idle" }
  | {
      kind: "generating";
      jobId: string;
      statusMessage: string;
      operationName: string;
      providerTaskId: string;
      stage: string;
      stageId?: PipelineStageId;
      progressPercent: number | null;
      estimatedRemainingSeconds: number | null;
      thumbnailUri: string | null;
      startedAtMillis: number;
      connectionWarning: string | null;
    }
  | { kind: "success"; creation: VideoCreation }
  | {
      kind: "config_required";
      engineName: string;
      title: string;
      guidance: string;
      blockedStageId?: PipelineStageId;
      checkpointSaved?: boolean;
    }
  | { kind: "error"; message: string; jobId?: string };

export interface LiveConnectivityState {
  deviceOnline: boolean;
  backendConfigured: boolean;
  backendReachable: boolean;
  isServerOnline: boolean;
  serverStatusText: string;
  statusMessage: string;
  availableModelIds: string[];
  guestModeEnabled: boolean;
  emailOtpConfigured: boolean;
  adminPinConfigured: boolean;
  lastCheckedAt: string | null;
}

export interface CountryDialCode {
  isoCode: string;
  name: string;
  dialCode: string;
  minDigits: number;
  maxDigits: number;
}

export interface LocalVideoModelSpec {
  id: string;
  displayName: string;
  family: string;
  architecture: string;
  format: string;
  description: string;
  license: string;
  sizeBytes: number;
  minRamBytes: number;
  minFreeStorageBytes: number;
  requires64Bit: boolean;
  requiresVulkan: boolean;
  supportedModes: GenerationModeId[];
  supportedDurations: number[];
  supportedResolutions: VideoResolution[];
  supportsFirstLastFrame: boolean;
  supportsCharacterReference: boolean;
  recommendedRuntime: string;
  cpuCompatibilityNote: string;
  gpuCompatibilityNote: string;
  targetOutputHint: string;
  isBuiltIn: boolean;
  supportedExtensions: string[];
  runtimeNote: string;
}

export interface InstalledLocalModelRecord {
  modelId: string;
  fileName: string;
  fileSizeBytes: number;
  sha256: string;
  sourceLabel: string;
  runtimeVerified: boolean;
  installedAtMillis: number;
}

export interface ThermalBatterySnapshot {
  batteryApiSupported: boolean;
  batteryLevelPercent: number | null;
  isCharging: boolean | null;
  thermalApiSupported: boolean;
  thermalStateLabel: string;
  warning: string | null;
}

export interface LocalRuntimeEvaluation {
  id: string;
  label: string;
  category: "NATIVE_ANDROID" | "WEB_GPU" | "WEB_CPU";
  status: CompatibilityStatus;
  summary: string;
  note: string;
}

export interface LocalVideoVerificationResult {
  fileName: string;
  fileSizeBytes: number;
  mimeType: string;
  playable: boolean;
  width: number | null;
  height: number | null;
  durationSeconds: number | null;
  expectedDurationSeconds: number | null;
  durationMatches: boolean | null;
  warnings: string[];
  error: string | null;
}

export type CompatibilityStatus = "COMPATIBLE" | "LIMITED" | "UNSUPPORTED";
export type CompatibilityVerdict =
  | "COMPATIBLE"
  | "PARTIALLY_COMPATIBLE"
  | "EXPERIMENTAL_MODE"
  | "NOT_COMPATIBLE";

export interface CompatibilitySectionResult {
  title: string;
  status: CompatibilityStatus;
  summary: string;
  detail: string;
}

export interface VideoCodecSupport {
  label: string;
  mime: string;
  isSupported: boolean;
  supports720p: boolean;
  supports1080p: boolean;
  supports4k: boolean;
  isHardwareAccelerated: boolean;
}

export interface DeviceCompatibilityReport {
  scannedAtMillis: number;
  overallCompatibility: CompatibilitySectionResult;
  deviceDetected: CompatibilitySectionResult;
  platformCompatibility: CompatibilitySectionResult;
  screenCompatibility: CompatibilitySectionResult;
  memoryStatus: CompatibilitySectionResult;
  graphicsCompatibility: CompatibilitySectionResult;
  videoPlaybackCompatibility: CompatibilitySectionResult;
  storageStatus: CompatibilitySectionResult;
  thermalBattery: ThermalBatterySnapshot;
  runtimeEvaluations: LocalRuntimeEvaluation[];
  codecs: VideoCodecSupport[];
  network: {
    isConnected: boolean;
    label: string;
  };
  screenClassLabel: string;
  adaptationsApplied: string[];
  limitations: string[];
  raw: {
    deviceModel: string;
    osVersion: string;
    browserSummary: string;
    cpuCores: number;
    cpuInstructionSetsNote: string;
    totalRamBytes: number | null;
    availableStorageBytes: number | null;
    totalStorageBytes: number | null;
    gpuVendor: string;
    gpuRenderer: string;
    webGpuSupported: boolean;
    webAssemblySupported: boolean;
    vulkanAccessible: boolean;
    openClAccessible: boolean;
    onnxRuntimeStatus: string;
    safeAiBudgetBytes: number;
    recommendedProfile: PerformanceProfileId;
    verdict: CompatibilityVerdict;
    verdictLabel: string;
    compatibilityMessage: string;
  };
}

export type RouteName =
  | "workspace"
  | "creations"
  | "profile"
  | "preview"
  | "local_models"
  | "device_compatibility"
  | "login"
  | "email_otp"
  | "phone_otp"
  | "link_phone";
