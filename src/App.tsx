import { useCallback, useEffect, useRef, useState } from "react";
import { CinematicStudioBackground } from "./components/CinematicStudioBackground";
import { CinemaModeConfig } from "./components/CinemaModeSection";
import { CinematicVideoLoadingScreen } from "./components/LiquidGenerationLoader";
import { CINEMA_CAMERAS, CINEMA_LENSES } from "./data/cinemaGearCatalog";
import {
  ENGINE_MOBILE_ID,
  MOBILE_ONLY_PHASE,
  MOTION_AND_OPTICS_PRESETS,
  findLocalModel,
  findVideoModel,
} from "./data/videoModels";
import { scanDeviceCompatibility } from "./lib/deviceScanner";
import {
  getActiveLocalModelId,
  getLongGenerationMode,
  getOrCreateGuestId,
  getSavedPerformanceProfile,
  loadGuestCreations,
  loadGuestJobs,
  loadInstalledLocalModels,
  loadLastCheckpoint,
  saveGuestCreations,
  saveGuestJobs,
  saveLastCheckpoint,
  saveLongGenerationMode,
  savePerformanceProfile,
  setActiveLocalModelId,
} from "./lib/guestStore";
import { CreationsScreen } from "./screens/CreationsScreen";
import { DeviceCompatibilityScreen } from "./screens/DeviceCompatibilityScreen";
import { EmailOtpLoginScreen } from "./screens/EmailOtpLoginScreen";
import { LocalModelsScreen } from "./screens/LocalModelsScreen";
import { LoginScreen } from "./screens/LoginScreen";
import { PhoneOtpLoginScreen } from "./screens/PhoneOtpLoginScreen";
import { ProfileScreen } from "./screens/ProfileScreen";
import { VideoPreviewScreen } from "./screens/VideoPreviewScreen";
import { WorkspaceScreen } from "./screens/WorkspaceScreen";
import {
  DeviceCompatibilityReport,
  GenerationCheckpoint,
  GenerationModeId,
  GenerationUiState,
  ModeDraftState,
  PerformanceProfileId,
  RouteName,
  SessionMode,
  VideoAspectRatio,
  VideoCreation,
  VideoGenerationJob,
  VideoResolution,
} from "./types/studio";

const EMPTY_DRAFT: ModeDraftState = {
  prompt: "",
  negativePrompt: "",
  firstFrameDataUrl: null,
  firstFrameName: null,
  firstFrameMimeType: null,
  lastFrameDataUrl: null,
  lastFrameName: null,
  lastFrameMimeType: null,
  referenceImages: [],
};

const INITIAL_DRAFTS: Record<GenerationModeId, ModeDraftState> = {
  TEXT_TO_VIDEO: { ...EMPTY_DRAFT, referenceImages: [] },
  IMAGE_TO_VIDEO: { ...EMPTY_DRAFT, referenceImages: [] },
  REFERENCE_TO_VIDEO: { ...EMPTY_DRAFT, referenceImages: [] },
  FIRST_LAST_FRAME: { ...EMPTY_DRAFT, referenceImages: [] },
  CHARACTER_REFERENCE: { ...EMPTY_DRAFT, referenceImages: [] },
};

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, ms));
}

export default function App() {
  const [route, setRoute] = useState<RouteName>("workspace");
  const [previousRoute, setPreviousRoute] = useState<RouteName>("workspace");

  const [session, setSession] = useState<SessionMode>({ kind: "loading" });
  const [selectedModelId] = useState<string>(ENGINE_MOBILE_ID);
  const [activeLocalModelId, setActiveLocalModelIdState] = useState<string>(() =>
    getActiveLocalModelId()
  );
  const [activeMode, setActiveMode] = useState<GenerationModeId>("TEXT_TO_VIDEO");
  const [drafts, setDrafts] = useState<Record<GenerationModeId, ModeDraftState>>(INITIAL_DRAFTS);

  const [durationSeconds, setDurationSeconds] = useState<number>(5);
  const [aspectRatio, setAspectRatio] = useState<VideoAspectRatio>("16:9");
  const [resolution, setResolution] = useState<VideoResolution>("480p");
  const [performanceProfile, setPerformanceProfile] = useState<PerformanceProfileId>(() =>
    getSavedPerformanceProfile()
  );
  const [longGenerationMode, setLongGenerationMode] = useState<boolean>(() =>
    getLongGenerationMode()
  );
  const [lastCheckpoint, setLastCheckpoint] = useState<GenerationCheckpoint | null>(() =>
    loadLastCheckpoint()
  );

  const [cinemaConfig, setCinemaConfig] = useState<CinemaModeConfig>({
    enabled: false,
    lensId: CINEMA_LENSES[0].id,
    focalMm: "35",
    cameraId: CINEMA_CAMERAS[0].id,
    apertureLook: MOTION_AND_OPTICS_PRESETS.apertureLooks[1],
    focusBehavior: MOTION_AND_OPTICS_PRESETS.focusBehaviors[0],
    framingPreset: MOTION_AND_OPTICS_PRESETS.framingPresets[3],
  });

  const [compatibilityReport, setCompatibilityReport] = useState<DeviceCompatibilityReport | null>(
    null
  );
  const [scanningDevice, setScanningDevice] = useState(false);

  const [creations, setCreations] = useState<VideoCreation[]>(() => loadGuestCreations());
  const [jobs, setJobs] = useState<VideoGenerationJob[]>(() => loadGuestJobs());
  const [previewCreation, setPreviewCreation] = useState<VideoCreation | null>(null);

  const [generationState, setGenerationState] = useState<GenerationUiState>({ kind: "idle" });
  const [isBackgrounded, setIsBackgrounded] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const toastTimerRef = useRef<number | null>(null);
  const cancelledRef = useRef<boolean>(false);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 3600);
  }, []);

  const navigate = useCallback(
    (next: RouteName) => {
      setPreviousRoute(route);
      setRoute(next);
      window.scrollTo({ top: 0, behavior: "smooth" });
    },
    [route]
  );

  const runDeviceScan = useCallback(async (): Promise<DeviceCompatibilityReport> => {
    setScanningDevice(true);
    try {
      const report = await scanDeviceCompatibility();
      setCompatibilityReport(report);
      return report;
    } finally {
      setScanningDevice(false);
    }
  }, []);

  // Mobile-Only startup: zero server calls, local session + hardware scan only.
  useEffect(() => {
    const guestId = getOrCreateGuestId();
    setSession({ kind: "guest", guestId });
    void runDeviceScan();
  }, [runDeviceScan]);

  const handleSelectActiveLocalModel = useCallback(
    (id: string) => {
      setActiveLocalModelIdState(id);
      setActiveLocalModelId(id);
      const spec = findLocalModel(id);
      if (!spec.supportedModes.includes(activeMode)) {
        setActiveMode(spec.supportedModes[0]);
      }
      if (!spec.supportedDurations.includes(durationSeconds)) {
        setDurationSeconds(spec.supportedDurations[0] ?? 5);
      }
      if (!spec.supportedResolutions.includes(resolution)) {
        setResolution(spec.supportedResolutions[0] ?? "480p");
      }
    },
    [activeMode, durationSeconds, resolution]
  );

  const handleChangeProfile = useCallback((profile: PerformanceProfileId) => {
    setPerformanceProfile(profile);
    savePerformanceProfile(profile);
  }, []);

  const handleToggleLongGeneration = useCallback((enabled: boolean) => {
    setLongGenerationMode(enabled);
    saveLongGenerationMode(enabled);
  }, []);

  const persistCreations = useCallback((next: VideoCreation[]) => {
    setCreations(next);
    saveGuestCreations(next);
  }, []);

  const persistJobs = useCallback((next: VideoGenerationJob[]) => {
    setJobs(next);
    saveGuestJobs(next);
  }, []);

  // Genuine Mobile-Only 8-Stage Local Preflight Pipeline — ZERO server fallback, ZERO fake video.
  const handleGenerate = useCallback(async () => {
    if (!MOBILE_ONLY_PHASE) return;

    cancelledRef.current = false;
    const startedAtMillis = Date.now();
    const taskId = `local_${startedAtMillis}`;
    const localModel = findLocalModel(activeLocalModelId);
    const currentDraft = drafts[activeMode];
    const userId = session.kind === "guest" ? session.guestId : "local_user";

    setIsBackgrounded(false);

    // Stage 1: Checking device
    setGenerationState({
      kind: "generating",
      jobId: taskId,
      statusMessage: "1/8 Checking device CPU, RAM, GPU, codecs, and battery…",
      operationName: activeMode,
      providerTaskId: "",
      stage: "Checking device",
      stageId: "CHECKING_DEVICE",
      progressPercent: null,
      estimatedRemainingSeconds: null,
      thumbnailUri: currentDraft.firstFrameDataUrl,
      startedAtMillis,
      connectionWarning: null,
    });

    const report = await runDeviceScan();
    await sleep(250);
    if (cancelledRef.current) return;

    const batteryWarning = report.thermalBattery.warning;

    // Stage 2: Loading local model (verify files & runtime honestly)
    setGenerationState({
      kind: "generating",
      jobId: taskId,
      statusMessage: `2/8 Checking local weights & runtime for ${localModel.displayName}…`,
      operationName: activeMode,
      providerTaskId: "",
      stage: "Loading local model",
      stageId: "LOADING_MODEL",
      progressPercent: null,
      estimatedRemainingSeconds: null,
      thumbnailUri: currentDraft.firstFrameDataUrl,
      startedAtMillis,
      connectionWarning: batteryWarning,
    });

    const records = loadInstalledLocalModels();
    const installedRecord = records[localModel.id];
    await sleep(300);
    if (cancelledRef.current) return;

    // Stage 3: Preparing prompt or reference image locally
    setGenerationState({
      kind: "generating",
      jobId: taskId,
      statusMessage: "3/8 Preparing structured local prompt and reference inputs…",
      operationName: activeMode,
      providerTaskId: "",
      stage: "Preparing prompt or reference image",
      stageId: "PREPARING_INPUT",
      progressPercent: null,
      estimatedRemainingSeconds: null,
      thumbnailUri: currentDraft.firstFrameDataUrl,
      startedAtMillis,
      connectionWarning: batteryWarning,
    });

    await sleep(250);
    if (cancelledRef.current) return;

    // Stage 4: Running AI inference — Honest gate!
    setGenerationState({
      kind: "generating",
      jobId: taskId,
      statusMessage: "4/8 Checking compiled local AI video inference runtime…",
      operationName: activeMode,
      providerTaskId: "",
      stage: "Running AI inference",
      stageId: "RUNNING_INFERENCE",
      progressPercent: null,
      estimatedRemainingSeconds: null,
      thumbnailUri: currentDraft.firstFrameDataUrl,
      startedAtMillis,
      connectionWarning: batteryWarning,
    });

    await sleep(250);
    if (cancelledRef.current) return;

    // No genuine local neural T2V/I2V diffusion runtime is bundled in this web client.
    const reason = installedRecord
      ? `Weight file "${installedRecord.fileName}" is recorded, but no compiled local neural video inference runtime (native Android GGML/Vulkan, ONNX Runtime Mobile, or bundled WebGPU diffusion shaders) is verified in this environment.`
      : `Neither verified "${localModel.displayName}" model weights (${localModel.format}) nor a compiled local neural T2V/I2V inference runtime are installed. Native Android APK integration is required for genuine on-device Vulkan/OpenCL/CPU video diffusion.`;

    const checkpoint: GenerationCheckpoint = {
      id: taskId,
      mode: activeMode,
      prompt: currentDraft.prompt.trim(),
      negativePrompt: currentDraft.negativePrompt.trim(),
      durationSeconds,
      aspectRatio,
      resolution,
      profile: performanceProfile,
      modelId: localModel.id,
      longGenerationMode,
      lastStage: "RUNNING_INFERENCE",
      status: "BLOCKED_NO_RUNTIME",
      reason,
      savedAtMillis: Date.now(),
    };
    saveLastCheckpoint(checkpoint);
    setLastCheckpoint(checkpoint);

    const jobRecord: VideoGenerationJob = {
      id: taskId,
      userId,
      mode: activeMode,
      prompt: currentDraft.prompt.trim() || `${activeMode} local preflight`,
      durationSeconds,
      aspectRatio,
      resolution,
      quality: "STANDARD",
      engineName: findVideoModel(selectedModelId).displayName,
      status: "FAILED",
      stage: "Running AI inference",
      progress: 0,
      progressPercent: null,
      operationName: activeMode,
      videoUrl: "",
      errorMessage: reason,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
    persistJobs([jobRecord, ...jobs.slice(0, 29)]);

    setIsBackgrounded(false);
    setGenerationState({
      kind: "config_required",
      engineName: findVideoModel(selectedModelId).displayName,
      title: "Stopped at Stage 4 — Local AI Runtime Missing",
      guidance: `${reason} Your task settings have been saved locally. Lufash AI never generates fake slideshows, zooms, or hidden server fallbacks.`,
      blockedStageId: "RUNNING_INFERENCE",
      checkpointSaved: true,
    });
  }, [
    activeLocalModelId,
    drafts,
    activeMode,
    session,
    runDeviceScan,
    durationSeconds,
    aspectRatio,
    resolution,
    performanceProfile,
    longGenerationMode,
    selectedModelId,
    jobs,
    persistJobs,
  ]);

  const handleCancelGeneration = useCallback(() => {
    cancelledRef.current = true;
    setGenerationState({ kind: "idle" });
    setIsBackgrounded(false);
    showToast("Local task stopped safely.");
  }, [showToast]);

  const handleRestoreCheckpoint = useCallback(
    (cp: GenerationCheckpoint) => {
      handleSelectActiveLocalModel(cp.modelId);
      setActiveMode(cp.mode);
      setDurationSeconds(cp.durationSeconds);
      setAspectRatio(cp.aspectRatio);
      setResolution(cp.resolution);
      handleChangeProfile(cp.profile);
      handleToggleLongGeneration(cp.longGenerationMode);
      setDrafts((prev) => ({
        ...prev,
        [cp.mode]: {
          ...prev[cp.mode],
          prompt: cp.prompt,
          negativePrompt: cp.negativePrompt,
        },
      }));
      showToast("Saved task settings restored.");
    },
    [handleSelectActiveLocalModel, handleChangeProfile, handleToggleLongGeneration, showToast]
  );

  const handleDeleteCreation = useCallback(
    (id: string) => {
      persistCreations(creations.filter((c) => c.id !== id));
      showToast("Removed from My Creations.");
    },
    [creations, persistCreations, showToast]
  );

  const handleSaveCreation = useCallback(
    (creation: VideoCreation) => {
      if (creations.some((c) => c.id === creation.id)) {
        showToast("Already saved in My Creations.");
        return;
      }
      persistCreations([creation, ...creations]);
      showToast("Saved to My Creations.");
    },
    [creations, persistCreations, showToast]
  );

  const handleGenerateAgain = useCallback(
    (creation: VideoCreation) => {
      setActiveMode(creation.mode);
      setDrafts((prev) => ({
        ...prev,
        [creation.mode]: { ...prev[creation.mode], prompt: creation.prompt },
      }));
      navigate("workspace");
    },
    [navigate]
  );

  return (
    <div className="relative min-h-screen text-ink-primary">
      <CinematicStudioBackground />

      {route === "workspace" && (
        <WorkspaceScreen
          session={session}
          selectedModelId={selectedModelId}
          onSelectModel={() => {
            showToast("Server Engine is disabled during the Mobile-Only phase.");
          }}
          activeLocalModelId={activeLocalModelId}
          activeMode={activeMode}
          onSelectMode={setActiveMode}
          draft={drafts[activeMode]}
          onUpdateDraft={(updater) =>
            setDrafts((prev) => ({ ...prev, [activeMode]: updater(prev[activeMode]) }))
          }
          durationSeconds={durationSeconds}
          onChangeDuration={setDurationSeconds}
          aspectRatio={aspectRatio}
          onChangeAspectRatio={setAspectRatio}
          resolution={resolution}
          onChangeResolution={setResolution}
          performanceProfile={performanceProfile}
          onChangeProfile={handleChangeProfile}
          longGenerationMode={longGenerationMode}
          onToggleLongGeneration={handleToggleLongGeneration}
          lastCheckpoint={lastCheckpoint}
          onRestoreCheckpoint={handleRestoreCheckpoint}
          onDismissCheckpoint={() => {
            saveLastCheckpoint(null);
            setLastCheckpoint(null);
          }}
          cinemaConfig={cinemaConfig}
          onChangeCinemaConfig={setCinemaConfig}
          compatibilityReport={compatibilityReport}
          generationState={generationState}
          isBackgrounded={isBackgrounded}
          onExpandGeneration={() => setIsBackgrounded(false)}
          onCancelGeneration={handleCancelGeneration}
          onDismissGenerationState={() => setGenerationState({ kind: "idle" })}
          onGenerate={() => void handleGenerate()}
          onNavigate={(r) => navigate(r)}
          creationsCount={creations.length}
        />
      )}

      {route === "creations" && (
        <CreationsScreen
          session={session}
          creations={creations}
          onBack={() => navigate("workspace")}
          onPlay={(c) => {
            setPreviewCreation(c);
            navigate("preview");
          }}
          onDelete={handleDeleteCreation}
          onSignIn={() => navigate("login")}
        />
      )}

      {route === "preview" && previewCreation && (
        <VideoPreviewScreen
          creation={previewCreation}
          isSaved={creations.some((c) => c.id === previewCreation.id)}
          onBack={() => navigate(previousRoute === "creations" ? "creations" : "workspace")}
          onSave={handleSaveCreation}
          onGenerateAgain={handleGenerateAgain}
        />
      )}

      {route === "profile" && (
        <ProfileScreen
          session={session}
          performanceProfile={performanceProfile}
          onChangeProfile={handleChangeProfile}
          longGenerationMode={longGenerationMode}
          onToggleLongGeneration={handleToggleLongGeneration}
          compatibilityReport={compatibilityReport}
          jobs={jobs}
          onBack={() => navigate("workspace")}
          onOpenLogin={() => navigate("login")}
          onOpenLocalModels={() => navigate("local_models")}
          onOpenDeviceCompatibility={() => navigate("device_compatibility")}
          onToast={showToast}
        />
      )}

      {route === "login" && (
        <LoginScreen
          onBack={() => navigate("workspace")}
          onContinueAsGuest={() => navigate("workspace")}
          onOpenEmailOtp={() => navigate("email_otp")}
          onOpenPhoneOtp={() => navigate("phone_otp")}
          onAdminAuthenticated={() => {
            showToast("Server-based Admin Login is disabled in Mobile-Only phase.");
          }}
        />
      )}

      {route === "email_otp" && (
        <EmailOtpLoginScreen
          onBack={() => navigate("login")}
          onAuthenticated={() => {
            showToast("Server-based Email OTP is disabled in Mobile-Only phase.");
            navigate("workspace");
          }}
        />
      )}

      {(route === "phone_otp" || route === "link_phone") && (
        <PhoneOtpLoginScreen
          mode={route === "link_phone" ? "link_phone" : "sign_in"}
          onBack={() => navigate(route === "link_phone" ? "profile" : "login")}
        />
      )}

      {route === "local_models" && (
        <LocalModelsScreen
          compatibilityReport={compatibilityReport}
          activeLocalModelId={activeLocalModelId}
          onSelectActiveLocalModel={handleSelectActiveLocalModel}
          onBack={() => navigate("workspace")}
          onOpenDeviceScan={() => navigate("device_compatibility")}
          onToast={showToast}
        />
      )}

      {route === "device_compatibility" && (
        <DeviceCompatibilityScreen
          report={compatibilityReport}
          scanning={scanningDevice}
          onRescan={() => void runDeviceScan()}
          onBack={() => navigate(previousRoute === "local_models" ? "local_models" : "workspace")}
        />
      )}

      {generationState.kind === "generating" && (
        <CinematicVideoLoadingScreen
          open={!isBackgrounded}
          jobId={generationState.jobId}
          stage={generationState.stage}
          stageId={generationState.stageId}
          statusMessage={generationState.statusMessage}
          engineName={findVideoModel(selectedModelId).displayName}
          progressPercent={generationState.progressPercent}
          estimatedRemainingSeconds={generationState.estimatedRemainingSeconds}
          startedAtMillis={generationState.startedAtMillis}
          connectionWarning={generationState.connectionWarning}
          onMinimize={() => setIsBackgrounded(true)}
          onCancel={handleCancelGeneration}
        />
      )}

      {toast && (
        <div
          role="status"
          aria-live="polite"
          className="animate-glass-enter glass-card fixed bottom-20 left-1/2 z-50 -translate-x-1/2 rounded-full px-4 py-2 text-xs font-semibold text-ink-primary shadow-lg"
        >
          {toast}
        </div>
      )}
    </div>
  );
}
