import React, { useMemo, useRef, useState } from "react";
import {
  AlertTriangle,
  BatteryCharging,
  CheckCircle2,
  ChevronDown,
  Clock,
  Cpu,
  FileCheck2,
  Film,
  HardDrive,
  Image as ImageIcon,
  Layers,
  Maximize2,
  Plus,
  Settings,
  ShieldAlert,
  Sparkles,
  Thermometer,
  Trash2,
  Type,
  Upload,
  User,
  Users,
  Wand2,
  X,
} from "lucide-react";
import { findCinemaCamera, findCinemaLens } from "../data/cinemaGearCatalog";
import {
  ALL_DURATION_CHOICES,
  GENERATION_MODES,
  MAX_REFERENCE_IMAGES,
  PERFORMANCE_PROFILES,
  findLocalModel,
  formatBytes,
  getModeMeta,
} from "../data/videoModels";
import { verifyLocalVideoFile } from "../lib/deviceScanner";
import { buildDirectorPlan } from "../lib/lufashDirector";
import { formatShortGuestId } from "../lib/guestStore";
import {
  DeviceCompatibilityReport,
  GenerationCheckpoint,
  GenerationModeId,
  GenerationUiState,
  LocalVideoVerificationResult,
  ModeDraftState,
  PerformanceProfileId,
  ReferenceImageItem,
  SessionMode,
  VideoAspectRatio,
  VideoResolution,
} from "../types/studio";
import { CinemaModeConfig, CinemaModeSection } from "../components/CinemaModeSection";
import { EngineDropdown } from "../components/EngineDropdown";
import {
  GlassCard,
  GlassChipPill,
  GlassGradientButton,
  GlassLogoHalo,
  GlassModal,
  StatusBadge,
} from "../components/GlassUI";
import { LiquidGenerationCard } from "../components/LiquidGenerationLoader";

interface WorkspaceScreenProps {
  session: SessionMode;
  selectedModelId: string;
  onSelectModel: (id: string) => void;
  activeLocalModelId: string;
  activeMode: GenerationModeId;
  onSelectMode: (mode: GenerationModeId) => void;
  draft: ModeDraftState;
  onUpdateDraft: (updater: (prev: ModeDraftState) => ModeDraftState) => void;
  durationSeconds: number;
  onChangeDuration: (sec: number) => void;
  aspectRatio: VideoAspectRatio;
  onChangeAspectRatio: (ratio: VideoAspectRatio) => void;
  resolution: VideoResolution;
  onChangeResolution: (res: VideoResolution) => void;
  performanceProfile: PerformanceProfileId;
  onChangeProfile: (p: PerformanceProfileId) => void;
  longGenerationMode: boolean;
  onToggleLongGeneration: (enabled: boolean) => void;
  lastCheckpoint: GenerationCheckpoint | null;
  onRestoreCheckpoint: (cp: GenerationCheckpoint) => void;
  onDismissCheckpoint: () => void;
  cinemaConfig: CinemaModeConfig;
  onChangeCinemaConfig: (next: CinemaModeConfig) => void;
  compatibilityReport: DeviceCompatibilityReport | null;
  generationState: GenerationUiState;
  isBackgrounded: boolean;
  onExpandGeneration: () => void;
  onCancelGeneration: () => void;
  onDismissGenerationState: () => void;
  onGenerate: () => void;
  onNavigate: (
    route: "creations" | "profile" | "local_models" | "device_compatibility" | "login"
  ) => void;
  creationsCount: number;
}

const MODE_ICONS: Record<GenerationModeId, React.ReactNode> = {
  TEXT_TO_VIDEO: <Type className="h-4 w-4" />,
  IMAGE_TO_VIDEO: <ImageIcon className="h-4 w-4" />,
  REFERENCE_TO_VIDEO: <Layers className="h-4 w-4" />,
  FIRST_LAST_FRAME: <Maximize2 className="h-4 w-4" />,
  CHARACTER_REFERENCE: <Users className="h-4 w-4" />,
};

function readFileAsDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ""));
    reader.onerror = () => reject(new Error("Failed to read file."));
    reader.readAsDataURL(file);
  });
}

export function WorkspaceScreen({
  session,
  selectedModelId,
  onSelectModel,
  activeLocalModelId,
  activeMode,
  onSelectMode,
  draft,
  onUpdateDraft,
  durationSeconds,
  onChangeDuration,
  aspectRatio,
  onChangeAspectRatio,
  resolution,
  onChangeResolution,
  performanceProfile,
  onChangeProfile,
  longGenerationMode,
  onToggleLongGeneration,
  lastCheckpoint,
  onRestoreCheckpoint,
  onDismissCheckpoint,
  cinemaConfig,
  onChangeCinemaConfig,
  compatibilityReport,
  generationState,
  isBackgrounded,
  onExpandGeneration,
  onCancelGeneration,
  onDismissGenerationState,
  onGenerate,
  onNavigate,
  creationsCount,
}: WorkspaceScreenProps) {
  const [showDirectorPlan, setShowDirectorPlan] = useState(false);
  const [showExperimentalModal, setShowExperimentalModal] = useState(false);
  const [uploadNotice, setUploadNotice] = useState<string | null>(null);
  const [mp4Result, setMp4Result] = useState<LocalVideoVerificationResult | null>(null);
  const [verifyingMp4, setVerifyingMp4] = useState(false);

  const firstFrameInputRef = useRef<HTMLInputElement | null>(null);
  const lastFrameInputRef = useRef<HTMLInputElement | null>(null);
  const refImagesInputRef = useRef<HTMLInputElement | null>(null);
  const verifyMp4InputRef = useRef<HTMLInputElement | null>(null);

  const localModel = findLocalModel(activeLocalModelId);
  const modeMeta = getModeMeta(activeMode);
  const isGenerating = generationState.kind === "generating";

  const selectedLens = findCinemaLens(cinemaConfig.lensId);
  const selectedCam = findCinemaCamera(cinemaConfig.cameraId);

  // Only expose generation modes supported by the selected local model.
  const visibleModes = useMemo(() => {
    return GENERATION_MODES.filter((m) => localModel.supportedModes.includes(m.id));
  }, [localModel.supportedModes]);

  const directorPlan = useMemo(
    () =>
      buildDirectorPlan({
        prompt: draft.prompt,
        negativePrompt: draft.negativePrompt,
        mode: activeMode,
        durationSeconds,
        aspectRatio,
        resolution,
        cinemaMode: cinemaConfig.enabled,
        lensMm: cinemaConfig.focalMm,
        cameraLabel: selectedCam ? `${selectedCam.brand} ${selectedCam.model}` : undefined,
        referenceImages: draft.referenceImages,
      }),
    [
      draft.prompt,
      draft.negativePrompt,
      draft.referenceImages,
      activeMode,
      durationSeconds,
      aspectRatio,
      resolution,
      cinemaConfig.enabled,
      cinemaConfig.focalMm,
      selectedCam,
    ]
  );

  const sessionLabel =
    session.kind === "guest"
      ? `Local Device · ${formatShortGuestId(session.guestId)}`
      : session.kind === "authenticated"
      ? session.displayName || "Local Profile"
      : "Scanning local device…";

  const handleSingleFramePick = async (slot: "first" | "last", files: FileList | null) => {
    const file = files?.[0];
    if (!file) return;
    if (!file.type.startsWith("image/")) {
      setUploadNotice("Please choose a valid image file (PNG, JPG, or WebP).");
      return;
    }
    try {
      const dataUrl = await readFileAsDataUrl(file);
      setUploadNotice(null);
      onUpdateDraft((prev) =>
        slot === "first"
          ? {
              ...prev,
              firstFrameDataUrl: dataUrl,
              firstFrameName: file.name,
              firstFrameMimeType: file.type,
            }
          : {
              ...prev,
              lastFrameDataUrl: dataUrl,
              lastFrameName: file.name,
              lastFrameMimeType: file.type,
            }
      );
    } catch {
      setUploadNotice("Could not load that image. Try another file.");
    }
  };

  const handleReferenceImagesPick = async (files: FileList | null) => {
    if (!files || files.length === 0) return;
    const available = MAX_REFERENCE_IMAGES - draft.referenceImages.length;
    if (available <= 0) {
      setUploadNotice(`Maximum ${MAX_REFERENCE_IMAGES} reference images reached.`);
      return;
    }
    const picked = Array.from(files).filter((f) => f.type.startsWith("image/"));
    if (picked.length === 0) {
      setUploadNotice("Please select image files (PNG, JPG, or WebP).");
      return;
    }
    const items: ReferenceImageItem[] = [];
    for (const file of picked.slice(0, available)) {
      try {
        const dataUrl = await readFileAsDataUrl(file);
        items.push({
          id: `ref_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`,
          dataUrl,
          name: file.name,
          mimeType: file.type,
          role: activeMode === "CHARACTER_REFERENCE" ? "CHARACTER" : "ASSET",
          uploadStatus: "IDLE",
        });
      } catch {
        // skip
      }
    }
    if (items.length > 0) {
      onUpdateDraft((prev) => ({
        ...prev,
        referenceImages: [...prev.referenceImages, ...items].slice(0, MAX_REFERENCE_IMAGES),
      }));
    }
  };

  const handleVerifyMp4 = async (files: FileList | null) => {
    const file = files?.[0];
    if (!file) return;
    setVerifyingMp4(true);
    try {
      const result = await verifyLocalVideoFile(file, durationSeconds);
      setMp4Result(result);
    } finally {
      setVerifyingMp4(false);
    }
  };

  const canGenerate = (() => {
    if (isGenerating) return false;
    if (activeMode === "TEXT_TO_VIDEO" && draft.prompt.trim().length < 3) return false;
    if (modeMeta.requiresFirstFrame && !draft.firstFrameDataUrl) return false;
    if (modeMeta.requiresLastFrame && !draft.lastFrameDataUrl) return false;
    if (modeMeta.requiresReferenceImages && draft.referenceImages.length === 0) return false;
    return true;
  })();

  const activeProfileSpec =
    PERFORMANCE_PROFILES.find((p) => p.id === performanceProfile) ?? PERFORMANCE_PROFILES[1];

  return (
    <div className="flex min-h-screen flex-col pb-24">
      <input
        ref={verifyMp4InputRef}
        type="file"
        accept="video/mp4,video/webm,video/*"
        className="hidden"
        onChange={(e) => {
          void handleVerifyMp4(e.target.files);
          e.target.value = "";
        }}
      />

      {/* Sticky Frosted Top Bar */}
      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <GlassLogoHalo size="sm" spin={isGenerating} />
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <h1 className="font-display text-base font-bold tracking-tight text-ink-primary sm:text-lg">
                  Lufash AI
                </h1>
                <StatusBadge dot tone="warning" className="hidden sm:inline-flex">
                  MOBILE ONLY
                </StatusBadge>
              </div>
              <p className="truncate font-mono text-[10px] font-medium text-ink-muted">
                {sessionLabel} · Zero Server
              </p>
            </div>
          </div>

          <nav className="flex items-center gap-1.5 sm:gap-2" aria-label="Studio navigation">
            <button
              type="button"
              onClick={() => onNavigate("creations")}
              className="glass-chip relative inline-flex cursor-pointer items-center gap-1.5 rounded-xl px-2.5 py-2 text-xs font-semibold text-ink-primary sm:px-3"
            >
              <Film className="h-3.5 w-3.5 text-accent-violet" />
              <span className="hidden sm:inline">Creations</span>
              {creationsCount > 0 && (
                <span className="rounded-full bg-accent-container px-1.5 font-mono text-[10px] text-accent-violet">
                  {creationsCount}
                </span>
              )}
            </button>
            <button
              type="button"
              onClick={() => onNavigate("local_models")}
              aria-label="Local AI Models"
              className="glass-chip inline-flex cursor-pointer items-center gap-1.5 rounded-xl px-2.5 py-2 text-xs font-semibold text-ink-primary"
            >
              <HardDrive className="h-3.5 w-3.5 text-accent-blue" />
              <span className="hidden md:inline">Models</span>
            </button>
            <button
              type="button"
              onClick={() => onNavigate("profile")}
              aria-label="Device settings"
              className="glass-chip flex h-9 w-9 cursor-pointer items-center justify-center rounded-xl text-ink-secondary"
            >
              <Settings className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={() => onNavigate("login")}
              aria-label="Profile"
              className="glass-chip flex h-9 w-9 cursor-pointer items-center justify-center rounded-xl text-accent-violet"
            >
              <User className="h-4 w-4" />
            </button>
          </nav>
        </div>
      </header>

      {/* Main Mobile-Only Studio Workspace */}
      <main className="mx-auto w-full max-w-5xl flex-1 space-y-5 px-4 pt-5 sm:px-6">
        {/* Background Running Stage Card */}
        {isGenerating && isBackgrounded && (
          <LiquidGenerationCard
            statusLabel={generationState.statusMessage}
            stage={generationState.stage}
            jobId={generationState.jobId}
            progressPercent={generationState.progressPercent}
            startedAtMillis={generationState.startedAtMillis}
            connectionWarning={generationState.connectionWarning}
            onExpand={onExpandGeneration}
            onCancel={onCancelGeneration}
          />
        )}

        {/* Saved Checkpoint Recovery Banner */}
        {lastCheckpoint && !isGenerating && (
          <GlassCard padding="sm" className="flex flex-wrap items-center justify-between gap-3">
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <StatusBadge tone="info">SAVED TASK</StatusBadge>
                <span className="font-display text-xs font-semibold text-ink-primary">
                  Previous {lastCheckpoint.mode === "IMAGE_TO_VIDEO" ? "I2V" : "T2V"} settings saved
                </span>
              </div>
              <p className="mt-0.5 truncate text-xs text-ink-secondary">{lastCheckpoint.reason}</p>
            </div>
            <div className="flex items-center gap-2">
              <GlassGradientButton
                size="sm"
                variant="subtle"
                onClick={() => onRestoreCheckpoint(lastCheckpoint)}
              >
                Restore
              </GlassGradientButton>
              <button
                type="button"
                aria-label="Dismiss saved task"
                onClick={onDismissCheckpoint}
                className="cursor-pointer rounded-lg p-1.5 text-ink-muted hover:bg-white/70"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          </GlassCard>
        )}

        {/* Locked Mobile-Only Engine Dropdown */}
        <section className="space-y-3" aria-label="Local engine status">
          <EngineDropdown
            selectedModelId={selectedModelId}
            onSelectModel={onSelectModel}
            mobileCompatibilityLabel={
              compatibilityReport?.raw.webGpuSupported ? "RUNTIME MISSING" : "NO LOCAL RUNTIME"
            }
          />

          {/* Compact Real Hardware, Thermal/Battery & Performance Profile Card */}
          <GlassCard padding="sm" className="space-y-3">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div className="flex min-w-0 items-start gap-2.5">
                <div className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-status-warning-bg text-status-warning">
                  <Cpu className="h-4 w-4" />
                </div>
                <div className="min-w-0">
                  <div className="font-display text-xs font-semibold text-ink-primary">
                    {compatibilityReport?.raw.verdictLabel || "Scanning local hardware…"}
                  </div>
                  <p className="mt-0.5 text-xs text-ink-secondary">
                    Target model:{" "}
                    <span className="font-semibold text-ink-primary">{localModel.displayName}</span>{" "}
                    · {localModel.format}. Server Engine is disabled in this phase.
                  </p>
                </div>
              </div>
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() => onNavigate("device_compatibility")}
                  className="glass-chip cursor-pointer rounded-xl px-2.5 py-1.5 text-xs font-semibold"
                >
                  Compatibility
                </button>
                <button
                  type="button"
                  onClick={() => onNavigate("local_models")}
                  className="glass-chip cursor-pointer rounded-xl px-2.5 py-1.5 text-xs font-semibold text-accent-violet"
                >
                  Model Manager
                </button>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2 border-t border-indigo-100/70 pt-3 sm:grid-cols-4">
              <div className="rounded-xl bg-white/75 px-2.5 py-2">
                <div className="font-mono text-[10px] text-ink-muted">CPU CORES</div>
                <div className="font-mono text-xs font-semibold text-ink-primary">
                  {compatibilityReport?.raw.cpuCores
                    ? `${compatibilityReport.raw.cpuCores} logical`
                    : "Hidden"}
                </div>
              </div>
              <div className="rounded-xl bg-white/75 px-2.5 py-2">
                <div className="font-mono text-[10px] text-ink-muted">REPORTED RAM</div>
                <div className="font-mono text-xs font-semibold text-ink-primary">
                  {formatBytes(compatibilityReport?.raw.totalRamBytes)}
                </div>
              </div>
              <div className="rounded-xl bg-white/75 px-2.5 py-2">
                <div className="flex items-center gap-1 font-mono text-[10px] text-ink-muted">
                  <BatteryCharging className="h-3 w-3" /> BATTERY
                </div>
                <div className="font-mono text-xs font-semibold text-ink-primary">
                  {compatibilityReport?.thermalBattery.batteryApiSupported &&
                  compatibilityReport.thermalBattery.batteryLevelPercent != null
                    ? `${compatibilityReport.thermalBattery.batteryLevelPercent}%${
                        compatibilityReport.thermalBattery.isCharging ? " ⚡" : ""
                      }`
                    : "API N/A"}
                </div>
              </div>
              <div className="rounded-xl bg-white/75 px-2.5 py-2">
                <div className="flex items-center gap-1 font-mono text-[10px] text-ink-muted">
                  <Thermometer className="h-3 w-3" /> THERMAL
                </div>
                <div className="truncate font-mono text-[11px] font-semibold text-ink-secondary">
                  Browser N/A
                </div>
              </div>
            </div>

            {compatibilityReport?.thermalBattery.warning && (
              <p className="rounded-xl bg-status-warning-bg px-3 py-2 text-xs text-status-warning">
                {compatibilityReport.thermalBattery.warning}
              </p>
            )}

            {/* LOW / BALANCED / ENHANCED Profiles + Long Generation Mode */}
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-indigo-100/70 pt-3">
              <div className="flex flex-wrap items-center gap-1.5">
                <span className="mr-1 font-mono text-[10px] font-semibold uppercase text-ink-muted">
                  Profile:
                </span>
                {PERFORMANCE_PROFILES.map((p) => (
                  <GlassChipPill
                    key={p.id}
                    active={performanceProfile === p.id}
                    onClick={() => onChangeProfile(p.id)}
                  >
                    {p.label}
                  </GlassChipPill>
                ))}
              </div>
              <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-semibold text-ink-primary">
                <input
                  type="checkbox"
                  checked={longGenerationMode}
                  onChange={(e) => onToggleLongGeneration(e.target.checked)}
                  className="h-4 w-4 rounded accent-accent-violet"
                />
                <span>Long Generation Mode (60–90 min safe)</span>
              </label>
            </div>
            <p className="text-[11px] text-ink-muted">{activeProfileSpec.detail}</p>
          </GlassCard>
        </section>

        {/* Active Generation Card (Central Clipboard / Studio Area) */}
        <GlassCard className="animate-glass-enter">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <StatusBadge tone="info">{modeMeta.badge}</StatusBadge>
                <h2 className="font-display text-lg font-semibold text-ink-primary">
                  {modeMeta.title}
                </h2>
              </div>
              <p className="mt-1 text-sm text-ink-secondary">{modeMeta.subtitle}</p>
            </div>
            <div className="flex items-center gap-1.5 font-mono text-[10px] text-ink-muted">
              <span className="rounded-lg bg-white/80 px-2 py-1">24 FPS</span>
              <span className="rounded-lg bg-white/80 px-2 py-1">{durationSeconds}s</span>
              <span className="rounded-lg bg-white/80 px-2 py-1">{aspectRatio}</span>
              <span className="rounded-lg bg-white/80 px-2 py-1">{resolution}</span>
            </div>
          </div>

          {/* Reference Image Slots */}
          {(modeMeta.supportsFirstFrame ||
            modeMeta.supportsLastFrame ||
            modeMeta.supportsReferenceImages) && (
            <div className="mt-4 border-t border-indigo-100/80 pt-4">
              {uploadNotice && (
                <div className="mb-3 rounded-xl bg-status-warning-bg px-3 py-2 text-xs text-status-warning">
                  {uploadNotice}
                </div>
              )}

              {(modeMeta.supportsFirstFrame || modeMeta.supportsLastFrame) && (
                <div
                  className={`grid gap-3 ${
                    modeMeta.supportsLastFrame ? "sm:grid-cols-2" : "grid-cols-1"
                  }`}
                >
                  {modeMeta.supportsFirstFrame && (
                    <div>
                      <input
                        ref={firstFrameInputRef}
                        type="file"
                        accept="image/*"
                        className="hidden"
                        onChange={(e) => {
                          void handleSingleFramePick("first", e.target.files);
                          e.target.value = "";
                        }}
                      />
                      <div className="mb-1.5 flex items-center justify-between text-xs font-semibold text-ink-primary">
                        <span>
                          {modeMeta.supportsLastFrame ? "First Frame" : "Source Reference Image"}
                        </span>
                        <span className="font-mono text-[10px] text-ink-muted">Required</span>
                      </div>
                      {draft.firstFrameDataUrl ? (
                        <div className="relative overflow-hidden rounded-2xl border border-indigo-100 bg-white">
                          <img
                            src={draft.firstFrameDataUrl}
                            alt="Selected reference frame"
                            className="h-44 w-full bg-glass-cool/40 object-contain"
                          />
                          <div className="absolute inset-x-2 bottom-2 flex items-center justify-between gap-2 rounded-xl bg-white/90 px-2.5 py-1.5 backdrop-blur">
                            <span className="truncate font-mono text-[10px] text-ink-primary">
                              {draft.firstFrameName || "Reference image"}
                            </span>
                            <div className="flex items-center gap-1">
                              <button
                                type="button"
                                onClick={() => firstFrameInputRef.current?.click()}
                                className="glass-chip cursor-pointer rounded-lg px-2 py-1 text-[10px] font-semibold"
                              >
                                Replace
                              </button>
                              <button
                                type="button"
                                aria-label="Remove image"
                                onClick={() =>
                                  onUpdateDraft((p) => ({
                                    ...p,
                                    firstFrameDataUrl: null,
                                    firstFrameName: null,
                                    firstFrameMimeType: null,
                                  }))
                                }
                                className="glass-chip flex h-6 w-6 cursor-pointer items-center justify-center rounded-lg text-status-error"
                              >
                                <Trash2 className="h-3 w-3" />
                              </button>
                            </div>
                          </div>
                        </div>
                      ) : (
                        <button
                          type="button"
                          onClick={() => firstFrameInputRef.current?.click()}
                          className="flex h-36 w-full cursor-pointer flex-col items-center justify-center gap-2 rounded-2xl border border-dashed border-indigo-300/80 bg-white/65 px-4 text-center transition hover:border-accent-violet hover:bg-white/95"
                        >
                          <Upload className="h-6 w-6 text-accent-violet" />
                          <span className="font-display text-xs font-semibold text-ink-primary">
                            Select {modeMeta.supportsLastFrame ? "First Frame" : "Image"} From Device
                          </span>
                          <span className="text-[11px] text-ink-muted">
                            Stays strictly on your device — never uploaded to a server
                          </span>
                        </button>
                      )}
                    </div>
                  )}

                  {modeMeta.supportsLastFrame && (
                    <div>
                      <input
                        ref={lastFrameInputRef}
                        type="file"
                        accept="image/*"
                        className="hidden"
                        onChange={(e) => {
                          void handleSingleFramePick("last", e.target.files);
                          e.target.value = "";
                        }}
                      />
                      <div className="mb-1.5 flex items-center justify-between text-xs font-semibold text-ink-primary">
                        <span>Last Frame</span>
                        <span className="font-mono text-[10px] text-ink-muted">Required</span>
                      </div>
                      {draft.lastFrameDataUrl ? (
                        <div className="relative overflow-hidden rounded-2xl border border-indigo-100 bg-white">
                          <img
                            src={draft.lastFrameDataUrl}
                            alt="Selected last frame"
                            className="h-44 w-full bg-glass-cool/40 object-contain"
                          />
                          <div className="absolute inset-x-2 bottom-2 flex items-center justify-between gap-2 rounded-xl bg-white/90 px-2.5 py-1.5 backdrop-blur">
                            <span className="truncate font-mono text-[10px] text-ink-primary">
                              {draft.lastFrameName || "Last frame"}
                            </span>
                            <button
                              type="button"
                              aria-label="Remove last frame"
                              onClick={() =>
                                onUpdateDraft((p) => ({
                                  ...p,
                                  lastFrameDataUrl: null,
                                  lastFrameName: null,
                                  lastFrameMimeType: null,
                                }))
                              }
                              className="glass-chip flex h-6 w-6 cursor-pointer items-center justify-center rounded-lg text-status-error"
                            >
                              <Trash2 className="h-3 w-3" />
                            </button>
                          </div>
                        </div>
                      ) : (
                        <button
                          type="button"
                          onClick={() => lastFrameInputRef.current?.click()}
                          className="flex h-36 w-full cursor-pointer flex-col items-center justify-center gap-2 rounded-2xl border border-dashed border-indigo-300/80 bg-white/65 px-4 text-center transition hover:border-accent-blue hover:bg-white/95"
                        >
                          <Upload className="h-6 w-6 text-accent-blue" />
                          <span className="font-display text-xs font-semibold text-ink-primary">
                            Select Last Frame
                          </span>
                          <span className="text-[11px] text-ink-muted">Ending keyframe target</span>
                        </button>
                      )}
                    </div>
                  )}
                </div>
              )}

              {modeMeta.supportsReferenceImages && (
                <div>
                  <input
                    ref={refImagesInputRef}
                    type="file"
                    accept="image/*"
                    multiple
                    className="hidden"
                    onChange={(e) => {
                      void handleReferenceImagesPick(e.target.files);
                      e.target.value = "";
                    }}
                  />
                  <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-5">
                    {draft.referenceImages.map((img, idx) => (
                      <div key={img.id} className="relative rounded-xl border border-indigo-100 bg-white p-1.5">
                        <img
                          src={img.dataUrl}
                          alt={`Reference ${idx + 1}`}
                          className="h-24 w-full rounded-lg object-cover"
                        />
                        <button
                          type="button"
                          aria-label={`Remove reference ${idx + 1}`}
                          onClick={() =>
                            onUpdateDraft((p) => ({
                              ...p,
                              referenceImages: p.referenceImages.filter((r) => r.id !== img.id),
                            }))
                          }
                          className="absolute right-2 top-2 flex h-5 w-5 cursor-pointer items-center justify-center rounded-full bg-white text-status-error shadow"
                        >
                          <X className="h-3 w-3" />
                        </button>
                      </div>
                    ))}
                    {draft.referenceImages.length < MAX_REFERENCE_IMAGES && (
                      <button
                        type="button"
                        onClick={() => refImagesInputRef.current?.click()}
                        className="flex h-[112px] cursor-pointer flex-col items-center justify-center gap-1 rounded-xl border border-dashed border-indigo-300 bg-white/60 text-xs font-semibold"
                      >
                        <Plus className="h-5 w-5 text-accent-violet" /> Add
                      </button>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}

          {/* Scene Prompt & Negative Prompt */}
          <div className="mt-4 space-y-3">
            <div>
              <div className="mb-1.5 flex items-center justify-between gap-2">
                <label
                  htmlFor="studio-prompt-input"
                  className="flex items-center gap-1.5 text-xs font-semibold text-ink-primary"
                >
                  <Wand2 className="h-3.5 w-3.5 text-accent-violet" />
                  {activeMode === "IMAGE_TO_VIDEO" ? "Motion & Scene Prompt" : "Scene Prompt"}
                </label>
                <span className="font-mono text-[10px] tabular-nums text-ink-muted">
                  {draft.prompt.length} / 2000
                </span>
              </div>
              <textarea
                id="studio-prompt-input"
                rows={4}
                maxLength={2000}
                value={draft.prompt}
                onChange={(e) => onUpdateDraft((p) => ({ ...p, prompt: e.target.value }))}
                placeholder="Describe environment, subject appearance, clothing, expressions, movements, camera angle, and lighting..."
                className="glass-input w-full resize-y rounded-2xl px-4 py-3 text-sm leading-relaxed placeholder:text-ink-muted/70"
              />
            </div>

            <div>
              <label
                htmlFor="studio-negative-input"
                className="mb-1 block font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted"
              >
                Negative Prompt / Continuity Guardrails (optional)
              </label>
              <input
                id="studio-negative-input"
                type="text"
                maxLength={500}
                value={draft.negativePrompt}
                onChange={(e) => onUpdateDraft((p) => ({ ...p, negativePrompt: e.target.value }))}
                placeholder="e.g., extra characters, deformed hands, flickering clothes, camera zoom"
                className="glass-input w-full rounded-xl px-3.5 py-2 text-xs"
              />
            </div>
          </div>

          {/* Collapsible Advanced Prompt Intelligence */}
          {draft.prompt.trim().length > 0 && (
            <div className="mt-3 rounded-xl border border-indigo-100/90 bg-white/70">
              <button
                type="button"
                onClick={() => setShowDirectorPlan((v) => !v)}
                className="flex w-full cursor-pointer items-center justify-between gap-2 px-3.5 py-2.5 text-left"
              >
                <div className="flex flex-wrap items-center gap-2 text-xs">
                  <Sparkles className="h-3.5 w-3.5 text-accent-violet" />
                  <span className="font-display font-semibold text-ink-primary">
                    Advanced Prompt Intelligence
                  </span>
                  <span className="font-mono text-[10px] text-ink-muted">
                    {directorPlan.sceneType} · {directorPlan.totalTargetFrames} frames @ 24fps
                  </span>
                </div>
                <ChevronDown
                  className={`h-4 w-4 text-ink-secondary transition-transform ${
                    showDirectorPlan ? "rotate-180" : ""
                  }`}
                />
              </button>

              {showDirectorPlan && (
                <div className="space-y-3 border-t border-indigo-100/80 px-3.5 pb-3.5 pt-3 text-xs">
                  <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                    <div className="rounded-lg bg-glass-cool/70 p-2.5">
                      <div className="font-mono text-[10px] text-ink-muted">ENVIRONMENT</div>
                      <div className="mt-0.5 font-medium text-ink-primary">
                        {directorPlan.details.sceneEnvironment}
                      </div>
                    </div>
                    <div className="rounded-lg bg-glass-lavender/70 p-2.5">
                      <div className="font-mono text-[10px] text-ink-muted">SUBJECTS & IDENTITY</div>
                      <div className="mt-0.5 font-medium text-ink-primary">
                        {directorPlan.detectedCharacterCount || 0} detected
                        {directorPlan.details.characterAppearance.length > 0
                          ? ` (${directorPlan.details.characterAppearance.join(", ")})`
                          : ""}
                      </div>
                    </div>
                    <div className="rounded-lg bg-glass-rose/70 p-2.5">
                      <div className="font-mono text-[10px] text-ink-muted">LIGHTING & SHADOWS</div>
                      <div className="mt-0.5 font-medium text-ink-primary">
                        {directorPlan.lightingAtmosphere}
                      </div>
                    </div>
                    <div className="rounded-lg bg-white/80 p-2.5">
                      <div className="font-mono text-[10px] text-ink-muted">CLOTHING / PROPS</div>
                      <div className="mt-0.5 font-medium text-ink-primary">
                        {directorPlan.details.clothingAndAccessories.join(", ") || "None specified"}
                      </div>
                    </div>
                    <div className="rounded-lg bg-white/80 p-2.5">
                      <div className="font-mono text-[10px] text-ink-muted">EXPRESSIONS & MOTION</div>
                      <div className="mt-0.5 font-medium text-ink-primary">
                        {[
                          ...directorPlan.details.facialExpressions,
                          ...directorPlan.details.bodyMovements,
                        ].join(", ") || "Prompt-default"}
                      </div>
                    </div>
                    <div className="rounded-lg bg-white/80 p-2.5">
                      <div className="font-mono text-[10px] text-ink-muted">CAMERA & DIALOGUE</div>
                      <div className="mt-0.5 font-medium text-ink-primary">
                        {directorPlan.cameraFraming}
                        {directorPlan.details.lipSyncRequired ? " · Lip-sync requested" : ""}
                      </div>
                    </div>
                  </div>

                  {directorPlan.details.continuityNotes.length > 0 && (
                    <div className="rounded-lg bg-glass-cool/55 px-2.5 py-2 text-[11px] text-ink-secondary">
                      {directorPlan.details.continuityNotes.join(" ")}
                    </div>
                  )}

                  {directorPlan.segments.map((seg) => (
                    <div
                      key={seg.index}
                      className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-200/70 bg-white/85 px-2.5 py-1.5"
                    >
                      <div className="min-w-0 flex-1">
                        <span className="mr-2 font-mono text-[10px] font-semibold text-accent-violet">
                          {seg.startSeconds}s–{seg.endSeconds}s
                        </span>
                        <span className="text-ink-primary">{seg.description}</span>
                      </div>
                      <span className="font-mono text-[10px] text-ink-muted">
                        f{seg.startFrame}–f{seg.endFrame}
                      </span>
                    </div>
                  ))}

                  {directorPlan.warnings.map((w) => (
                    <p
                      key={w}
                      className="rounded-lg bg-status-warning-bg px-2.5 py-1.5 text-[11px] text-status-warning"
                    >
                      {w}
                    </p>
                  ))}
                </div>
              )}
            </div>
          )}

          {/* Supported Output Settings for Active Local Model */}
          <div className="mt-5 grid gap-4 border-t border-indigo-100/80 pt-4 sm:grid-cols-3">
            <div>
              <div className="mb-2 flex items-center gap-1.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                <Clock className="h-3 w-3" /> Duration
              </div>
              <div className="flex flex-wrap gap-1.5">
                {ALL_DURATION_CHOICES.map((sec) => {
                  const supported = localModel.supportedDurations.includes(sec);
                  return (
                    <GlassChipPill
                      key={sec}
                      active={durationSeconds === sec}
                      disabled={!supported}
                      onClick={() => onChangeDuration(sec)}
                    >
                      {sec}s
                    </GlassChipPill>
                  );
                })}
              </div>
            </div>

            <div>
              <div className="mb-2 flex items-center gap-1.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                <Maximize2 className="h-3 w-3" /> Aspect Ratio
              </div>
              <div className="flex flex-wrap gap-1.5">
                {(["16:9", "9:16", "1:1"] as VideoAspectRatio[]).map((ratio) => (
                  <GlassChipPill
                    key={ratio}
                    active={aspectRatio === ratio}
                    onClick={() => onChangeAspectRatio(ratio)}
                  >
                    {ratio}
                  </GlassChipPill>
                ))}
              </div>
            </div>

            <div>
              <div className="mb-2 flex items-center gap-1.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                <Film className="h-3 w-3" /> Resolution
              </div>
              <div className="flex flex-wrap gap-1.5">
                {(["480p", "720p", "1080p"] as VideoResolution[]).map((res) => {
                  const supported = localModel.supportedResolutions.includes(res);
                  return (
                    <GlassChipPill
                      key={res}
                      active={resolution === res}
                      disabled={!supported}
                      onClick={() => onChangeResolution(res)}
                    >
                      {res}
                    </GlassChipPill>
                  );
                })}
              </div>
            </div>
          </div>
        </GlassCard>

        {/* Cinema Mode Section (kept intact!) */}
        <CinemaModeSection config={cinemaConfig} onChange={onChangeCinemaConfig} />

        {/* Real Local MP4 Output Verifier */}
        <GlassCard padding="sm" className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-start gap-2.5">
              <div className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-glass-sky text-accent-blue">
                <FileCheck2 className="h-4 w-4" />
              </div>
              <div>
                <h3 className="font-display text-xs font-semibold text-ink-primary">
                  Local MP4 Export Verifier
                </h3>
                <p className="text-[11px] text-ink-secondary">
                  Verify any local MP4 file&apos;s real playability, dimensions, and exact duration against{" "}
                  {durationSeconds}s.
                </p>
              </div>
            </div>
            <GlassGradientButton
              size="sm"
              variant="subtle"
              disabled={verifyingMp4}
              onClick={() => verifyMp4InputRef.current?.click()}
            >
              {verifyingMp4 ? "Decoding…" : "Verify Local Video"}
            </GlassGradientButton>
          </div>

          {mp4Result && (
            <div
              className={`rounded-xl border px-3 py-2.5 text-xs ${
                mp4Result.playable
                  ? "border-emerald-200 bg-status-success-bg/75"
                  : "border-rose-200 bg-status-error-bg/75"
              }`}
            >
              <div className="flex items-center gap-1.5 font-semibold">
                {mp4Result.playable ? (
                  <CheckCircle2 className="h-4 w-4 text-status-success" />
                ) : (
                  <AlertTriangle className="h-4 w-4 text-status-error" />
                )}
                <span>{mp4Result.fileName}</span>
              </div>
              {mp4Result.error ? (
                <p className="mt-1 text-status-error">{mp4Result.error}</p>
              ) : (
                <div className="mt-1.5 flex flex-wrap gap-3 font-mono text-[11px] text-ink-primary">
                  <span>{mp4Result.width}×{mp4Result.height}</span>
                  <span>
                    Duration:{" "}
                    {mp4Result.durationSeconds != null
                      ? `${mp4Result.durationSeconds.toFixed(2)}s`
                      : "Unknown"}
                  </span>
                  <span>Size: {formatBytes(mp4Result.fileSizeBytes)}</span>
                  {mp4Result.durationMatches != null && (
                    <span
                      className={
                        mp4Result.durationMatches ? "text-status-success" : "text-status-warning"
                      }
                    >
                      {mp4Result.durationMatches ? "Duration matches" : "Duration mismatch"}
                    </span>
                  )}
                </div>
              )}
              {mp4Result.warnings.map((w) => (
                <p key={w} className="mt-1 text-[11px] text-status-warning">
                  {w}
                </p>
              ))}
            </div>
          )}
        </GlassCard>

        {/* Honest Runtime Blocker Banner */}
        {generationState.kind === "config_required" && (
          <GlassCard className="border-amber-200/90 bg-status-warning-bg/75">
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-status-warning" />
                <div>
                  <h3 className="font-display text-sm font-semibold text-status-warning">
                    {generationState.title}
                  </h3>
                  <p className="mt-1 text-xs leading-relaxed text-ink-primary">
                    {generationState.guidance}
                  </p>
                  <div className="mt-3 flex flex-wrap gap-2">
                    <GlassGradientButton
                      size="sm"
                      variant="subtle"
                      onClick={() => onNavigate("local_models")}
                    >
                      Open Model Manager
                    </GlassGradientButton>
                    <GlassGradientButton
                      size="sm"
                      variant="subtle"
                      onClick={() => onNavigate("device_compatibility")}
                    >
                      View Full Device Scan
                    </GlassGradientButton>
                  </div>
                </div>
              </div>
              <button
                type="button"
                aria-label="Dismiss notice"
                onClick={onDismissGenerationState}
                className="cursor-pointer rounded-lg p-1 text-ink-secondary hover:bg-white/60"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          </GlassCard>
        )}

        {generationState.kind === "error" && (
          <GlassCard className="border-rose-200/90 bg-status-error-bg/75">
            <div className="flex items-start justify-between gap-3">
              <p className="text-xs text-status-error">{generationState.message}</p>
              <button
                type="button"
                aria-label="Dismiss error"
                onClick={onDismissGenerationState}
                className="cursor-pointer rounded-lg p-1 text-ink-secondary"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          </GlassCard>
        )}

        {/* Primary Mobile-Only Action */}
        <div className="space-y-2 pb-2">
          <GlassGradientButton
            fullWidth
            size="lg"
            variant="admin"
            disabled={!canGenerate}
            onClick={() => setShowExperimentalModal(true)}
          >
            {isGenerating ? (
              <>Running local device pipeline…</>
            ) : (
              <>
                <Cpu className="h-4 w-4" /> Run Local Engine Check & Generate
              </>
            )}
          </GlassGradientButton>
          <p className="text-center text-[11px] text-ink-muted">
            {cinemaConfig.enabled && selectedLens && selectedCam
              ? `${selectedCam.brand} ${selectedCam.model} + ${selectedLens.brand} ${selectedLens.model} (${cinemaConfig.focalMm}mm) · `
              : ""}
            Mobile-Only · Zero server fallback · Zero fake slideshow output
          </p>
        </div>
      </main>

      {/* Bottom Mode Bar — Shows ONLY Modes Supported by Selected Local Model */}
      <nav
        aria-label="Supported local generation modes"
        className="glass-bottombar fixed bottom-0 left-0 right-0 z-20"
      >
        <div className="no-scrollbar mx-auto flex max-w-5xl items-center justify-center gap-2 overflow-x-auto px-3 py-2.5 sm:px-6">
          {visibleModes.map((mode) => {
            const active = activeMode === mode.id;
            return (
              <button
                key={mode.id}
                type="button"
                onClick={() => onSelectMode(mode.id)}
                className={`flex shrink-0 cursor-pointer items-center gap-1.5 rounded-xl px-4 py-2 text-xs font-semibold transition ${
                  active ? "glass-chip-active" : "glass-chip"
                }`}
              >
                {MODE_ICONS[mode.id]}
                <span>{mode.shortTitle}</span>
              </button>
            );
          })}
        </div>
      </nav>

      {/* Honest Safety & Runtime Gate Modal */}
      <GlassModal
        open={showExperimentalModal}
        title="On-Device Runtime Preflight"
        subtitle="LUFASH 1.0.0 — MOBILE DEVICE (NO SERVER)"
        onClose={() => setShowExperimentalModal(false)}
      >
        <div className="space-y-3 text-xs leading-relaxed text-ink-secondary">
          <div className="rounded-xl bg-status-warning-bg p-3 text-status-warning">
            Running the real 8-stage local pipeline will verify your device, battery,{" "}
            <strong>{localModel.displayName}</strong> weight file, and local neural inference
            runtime.
          </div>
          <p>
            No fake zoom animations, still-image slideshows, or server fallbacks will ever be
            substituted. If the required neural runtime or verified model weights are missing, the
            pipeline will halt honestly at Stage 4 and save your task settings locally.
          </p>
          <div className="flex flex-wrap justify-end gap-2 pt-2">
            <GlassGradientButton
              variant="subtle"
              size="sm"
              onClick={() => setShowExperimentalModal(false)}
            >
              Cancel
            </GlassGradientButton>
            <GlassGradientButton
              variant="admin"
              size="sm"
              onClick={() => {
                setShowExperimentalModal(false);
                onGenerate();
              }}
            >
              Start Preflight Check
            </GlassGradientButton>
          </div>
        </div>
      </GlassModal>
    </div>
  );
}
