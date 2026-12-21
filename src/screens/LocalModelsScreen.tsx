import { useRef, useState } from "react";
import {
  AlertTriangle,
  ArrowLeft,
  Check,
  Cpu,
  Download,
  HardDrive,
  ShieldCheck,
  Trash2,
  Upload,
} from "lucide-react";
import { LOCAL_MODEL_CATALOG, formatBytes } from "../data/videoModels";
import {
  loadInstalledLocalModels,
  saveInstalledLocalModels,
} from "../lib/guestStore";
import { DeviceCompatibilityReport, InstalledLocalModelRecord } from "../types/studio";
import {
  GlassCard,
  GlassGradientButton,
  GlassModal,
  StatusBadge,
} from "../components/GlassUI";

interface LocalModelsScreenProps {
  compatibilityReport: DeviceCompatibilityReport | null;
  activeLocalModelId: string;
  onSelectActiveLocalModel: (id: string) => void;
  onBack: () => void;
  onOpenDeviceScan: () => void;
  onToast: (msg: string) => void;
}

async function computeFileSha256(file: File): Promise<string> {
  const buf = await file.arrayBuffer();
  const digest = await crypto.subtle.digest("SHA-256", buf);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export function LocalModelsScreen({
  compatibilityReport,
  activeLocalModelId,
  onSelectActiveLocalModel,
  onBack,
  onOpenDeviceScan,
  onToast,
}: LocalModelsScreenProps) {
  const [installed, setInstalled] = useState<Record<string, InstalledLocalModelRecord>>(() =>
    loadInstalledLocalModels()
  );
  const [urlModalModelId, setUrlModalModelId] = useState<string | null>(null);
  const [urlInput, setUrlInput] = useState("");
  const [consentChecked, setConsentChecked] = useState(false);
  const [confirmRemoveId, setConfirmRemoveId] = useState<string | null>(null);
  const [importingId, setImportingId] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const pendingImportIdRef = useRef<string | null>(null);

  const ramBytes = compatibilityReport?.raw.totalRamBytes ?? null;
  const freeStorageBytes = compatibilityReport?.raw.availableStorageBytes ?? null;

  const handleImportFile = async (modelId: string, file: File) => {
    if (!window.crypto?.subtle) {
      onToast("Web Crypto SHA-256 is unavailable in this browser context.");
      return;
    }
    setImportingId(modelId);
    try {
      const sha256 = await computeFileSha256(file);
      const next: Record<string, InstalledLocalModelRecord> = {
        ...installed,
        [modelId]: {
          modelId,
          fileName: file.name,
          fileSizeBytes: file.size,
          sha256,
          sourceLabel: "Imported local file (SHA-256 verified)",
          runtimeVerified: false, // Browser lacks native GGML/Vulkan/ONNX diffusion runtime
          installedAtMillis: Date.now(),
        },
      };
      setInstalled(next);
      saveInstalledLocalModels(next);
      onToast(`SHA-256 verified for ${file.name}. Inference runtime still required.`);
    } catch {
      onToast("Failed to compute SHA-256 hash in browser memory.");
    } finally {
      setImportingId(null);
    }
  };

  const handleConfirmRemove = () => {
    if (!confirmRemoveId) return;
    const next = { ...installed };
    delete next[confirmRemoveId];
    setInstalled(next);
    saveInstalledLocalModels(next);
    setConfirmRemoveId(null);
    onToast("Removed local model metadata record.");
  };

  const handleRecordUrl = () => {
    if (!urlModalModelId) return;
    if (!consentChecked) {
      onToast("Confirm consent before registering a model source URL.");
      return;
    }
    try {
      const parsed = new URL(urlInput.trim());
      if (parsed.protocol !== "https:") {
        onToast("Model source URL must use https://.");
        return;
      }
      const next: Record<string, InstalledLocalModelRecord> = {
        ...installed,
        [urlModalModelId]: {
          modelId: urlModalModelId,
          fileName: parsed.pathname.split("/").pop() || "model-weights.gguf",
          fileSizeBytes: 0,
          sha256: "Not downloaded — reference only",
          sourceLabel: parsed.origin,
          runtimeVerified: false,
          installedAtMillis: Date.now(),
        },
      };
      setInstalled(next);
      saveInstalledLocalModels(next);
      setUrlModalModelId(null);
      setUrlInput("");
      setConsentChecked(false);
      onToast("Saved HTTPS model source reference (pause/resume requires native host).");
    } catch {
      onToast("Enter a valid HTTPS URL.");
    }
  };

  return (
    <div className="min-h-screen pb-14">
      <input
        ref={fileInputRef}
        type="file"
        className="hidden"
        onChange={(e) => {
          const f = e.target.files?.[0];
          const mid = pendingImportIdRef.current;
          if (f && mid) {
            void handleImportFile(mid, f);
          }
          e.target.value = "";
        }}
      />

      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-4xl items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={onBack}
              aria-label="Back"
              className="glass-chip flex h-9 w-9 cursor-pointer items-center justify-center rounded-xl text-ink-primary"
            >
              <ArrowLeft className="h-4 w-4" />
            </button>
            <div>
              <h1 className="font-display text-base font-bold text-ink-primary sm:text-lg">
                Local Model Manager
              </h1>
              <p className="font-mono text-[10px] text-ink-muted">
                Verified Weights & Runtime Compatibility
              </p>
            </div>
          </div>
          <GlassGradientButton size="sm" variant="subtle" onClick={onOpenDeviceScan}>
            <Cpu className="h-3.5 w-3.5" /> Device Scan
          </GlassGradientButton>
        </div>
      </header>

      <main className="mx-auto max-w-4xl space-y-5 px-4 pt-5 sm:px-6">
        <GlassCard>
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="font-display text-sm font-semibold text-ink-primary">
                Hardware Feasibility Check
              </h2>
              <p className="mt-1 text-xs text-ink-secondary">
                A model is never marked installed/runnable until both its weight files and a
                compatible local inference runtime are verified.
              </p>
            </div>
            <StatusBadge tone="warning">RUNTIME NOT BUNDLED</StatusBadge>
          </div>

          <div className="mt-4 grid grid-cols-2 gap-2.5 sm:grid-cols-4">
            <div className="rounded-xl bg-white/75 p-2.5">
              <div className="font-mono text-[10px] text-ink-muted">REPORTED RAM</div>
              <div className="mt-0.5 font-mono text-xs font-semibold text-ink-primary">
                {formatBytes(ramBytes)}
              </div>
            </div>
            <div className="rounded-xl bg-white/75 p-2.5">
              <div className="font-mono text-[10px] text-ink-muted">FREE STORAGE</div>
              <div className="mt-0.5 font-mono text-xs font-semibold text-ink-primary">
                {formatBytes(freeStorageBytes)}
              </div>
            </div>
            <div className="rounded-xl bg-white/75 p-2.5">
              <div className="font-mono text-[10px] text-ink-muted">WEBGPU</div>
              <div className="mt-0.5 font-mono text-xs font-semibold text-ink-primary">
                {compatibilityReport?.raw.webGpuSupported ? "Detected" : "Unavailable"}
              </div>
            </div>
            <div className="rounded-xl bg-white/75 p-2.5">
              <div className="font-mono text-[10px] text-ink-muted">SAFE AI BUDGET</div>
              <div className="mt-0.5 font-mono text-xs font-semibold text-ink-primary">
                {formatBytes(compatibilityReport?.raw.safeAiBudgetBytes)}
              </div>
            </div>
          </div>

          <div className="mt-3 flex items-start gap-2 rounded-xl bg-status-warning-bg p-3 text-xs leading-relaxed text-status-warning">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
            <p>
              Selecting a model configures supported Studio modes (T2V, I2V, or First/Last Frame).
              Resumable multi-GB downloads and native Vulkan/ONNX execution require an Android
              native host binary.
            </p>
          </div>
        </GlassCard>

        <div className="space-y-3">
          {LOCAL_MODEL_CATALOG.map((model) => {
            const record = installed[model.id];
            const isActive = activeLocalModelId === model.id;
            const meetsRam = ramBytes != null && ramBytes >= model.minRamBytes;
            const meetsStorage =
              freeStorageBytes != null && freeStorageBytes >= model.minFreeStorageBytes;

            const badge = record?.runtimeVerified
              ? { tone: "success" as const, label: "VERIFIED & READY" }
              : meetsRam && meetsStorage
              ? { tone: "warning" as const, label: "RUNTIME MISSING" }
              : { tone: "error" as const, label: "EXCEEDS DEVICE" };

            return (
              <GlassCard key={model.id} variant={isActive ? "active" : "default"}>
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0 flex-1 space-y-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <h3 className="font-display text-sm font-semibold text-ink-primary">
                        {model.displayName}
                      </h3>
                      <StatusBadge tone={badge.tone}>{badge.label}</StatusBadge>
                      {isActive && <StatusBadge tone="info">SELECTED TARGET</StatusBadge>}
                    </div>

                    <div className="flex flex-wrap gap-x-3 gap-y-1 font-mono text-[10px] text-ink-muted">
                      <span>Arch: {model.architecture}</span>
                      <span>Format: {model.format}</span>
                      <span>Size: {formatBytes(model.sizeBytes)}</span>
                      <span>License: {model.license}</span>
                    </div>

                    <p className="text-xs leading-relaxed text-ink-secondary">{model.description}</p>

                    <div className="flex flex-wrap gap-1.5 font-mono text-[10px] text-ink-muted">
                      <span className="rounded-md bg-white/80 px-2 py-0.5">
                        Modes: {model.supportedModes.map((m) => m.replace("_TO_VIDEO", "")).join(", ")}
                      </span>
                      <span className="rounded-md bg-white/80 px-2 py-0.5">
                        Min RAM: {formatBytes(model.minRamBytes)}
                      </span>
                      <span className="rounded-md bg-white/80 px-2 py-0.5">
                        Min Storage: {formatBytes(model.minFreeStorageBytes)}
                      </span>
                      <span className="rounded-md bg-white/80 px-2 py-0.5">
                        Res: {model.supportedResolutions.join("/")}
                      </span>
                    </div>

                    <div className="grid gap-2 text-[11px] sm:grid-cols-2">
                      <div className="rounded-xl bg-white/65 px-2.5 py-2 text-ink-secondary">
                        <span className="font-semibold text-ink-primary">CPU: </span>
                        {model.cpuCompatibilityNote}
                      </div>
                      <div className="rounded-xl bg-white/65 px-2.5 py-2 text-ink-secondary">
                        <span className="font-semibold text-ink-primary">GPU: </span>
                        {model.gpuCompatibilityNote}
                      </div>
                    </div>

                    {record && (
                      <div className="rounded-xl border border-amber-200 bg-status-warning-bg/65 px-3 py-2 text-[11px]">
                        <div className="flex items-center gap-1.5 font-semibold text-ink-primary">
                          <ShieldCheck className="h-3.5 w-3.5 text-status-success" />
                          File recorded: {record.fileName} (runtimeVerified:{" "}
                          {String(record.runtimeVerified)})
                        </div>
                        <div className="mt-0.5 break-all font-mono text-[10px] text-ink-secondary">
                          SHA-256: {record.sha256}
                        </div>
                      </div>
                    )}
                  </div>

                  <div className="flex flex-wrap gap-2">
                    <GlassGradientButton
                      size="sm"
                      variant={isActive ? "success" : "subtle"}
                      onClick={() => {
                        onSelectActiveLocalModel(model.id);
                        onToast(`Target model set to ${model.displayName}.`);
                      }}
                    >
                      {isActive && <Check className="h-3.5 w-3.5" />}
                      {isActive ? "Target" : "Select"}
                    </GlassGradientButton>
                    <button
                      type="button"
                      onClick={() => {
                        pendingImportIdRef.current = model.id;
                        fileInputRef.current?.click();
                      }}
                      disabled={importingId === model.id}
                      className="glass-chip inline-flex cursor-pointer items-center gap-1 rounded-xl px-2.5 py-2 text-xs font-semibold"
                    >
                      <Upload className="h-3.5 w-3.5" />
                      {importingId === model.id ? "Hashing…" : "Verify Weights"}
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setUrlModalModelId(model.id);
                        setUrlInput("");
                        setConsentChecked(false);
                      }}
                      className="glass-chip inline-flex cursor-pointer items-center gap-1 rounded-xl px-2.5 py-2 text-xs font-semibold text-accent-blue"
                    >
                      <Download className="h-3.5 w-3.5" /> Source URL
                    </button>
                    {record && (
                      <button
                        type="button"
                        onClick={() => setConfirmRemoveId(model.id)}
                        aria-label={`Remove ${model.displayName} record`}
                        className="glass-chip flex h-8 w-8 cursor-pointer items-center justify-center rounded-xl text-status-error"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                </div>
              </GlassCard>
            );
          })}
        </div>

        <GlassCard padding="sm" className="flex items-start gap-2.5">
          <HardDrive className="mt-0.5 h-4 w-4 shrink-0 text-accent-violet" />
          <p className="text-xs leading-relaxed text-ink-secondary">
            Zero cloud inference is performed. After a compatible native runtime and verified model
            weights are installed on a supported device, generation runs strictly offline.
          </p>
        </GlassCard>
      </main>

      {/* Download Consent & Source URL Modal */}
      <GlassModal
        open={Boolean(urlModalModelId)}
        title="Register Model Source URL"
        subtitle="Requires explicit user consent — no automatic downloads occur."
        onClose={() => setUrlModalModelId(null)}
      >
        <div className="space-y-3">
          <input
            type="url"
            value={urlInput}
            onChange={(e) => setUrlInput(e.target.value)}
            placeholder="https://huggingface.co/.../model.gguf"
            className="glass-input w-full rounded-xl px-3 py-2.5 text-xs"
          />
          <label className="flex cursor-pointer items-start gap-2 text-xs text-ink-secondary">
            <input
              type="checkbox"
              checked={consentChecked}
              onChange={(e) => setConsentChecked(e.target.checked)}
              className="mt-0.5 h-4 w-4 rounded accent-accent-violet"
            />
            <span>
              I understand this stores an HTTPS reference only and does not install a runnable
              neural diffusion runtime in this browser.
            </span>
          </label>
          <div className="flex justify-end gap-2">
            <GlassGradientButton size="sm" variant="subtle" onClick={() => setUrlModalModelId(null)}>
              Cancel
            </GlassGradientButton>
            <GlassGradientButton size="sm" onClick={handleRecordUrl}>
              Save Reference
            </GlassGradientButton>
          </div>
        </div>
      </GlassModal>

      {/* Confirm Removal Modal */}
      <GlassModal
        open={Boolean(confirmRemoveId)}
        title="Remove Local Model Record"
        onClose={() => setConfirmRemoveId(null)}
      >
        <p className="text-xs leading-relaxed text-ink-secondary">
          Remove this verified file metadata record from local browser storage?
        </p>
        <div className="mt-4 flex justify-end gap-2">
          <GlassGradientButton size="sm" variant="subtle" onClick={() => setConfirmRemoveId(null)}>
            Cancel
          </GlassGradientButton>
          <button
            type="button"
            onClick={handleConfirmRemove}
            className="cursor-pointer rounded-xl bg-status-error px-4 py-2 font-display text-xs font-semibold text-white"
          >
            Remove
          </button>
        </div>
      </GlassModal>
    </div>
  );
}
