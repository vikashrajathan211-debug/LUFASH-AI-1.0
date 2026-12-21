import {
  ArrowLeft,
  Bell,
  Cpu,
  HardDrive,
  Lock,
  Server,
  Smartphone,
  User,
} from "lucide-react";
import { PERFORMANCE_PROFILES } from "../data/videoModels";
import {
  DeviceCompatibilityReport,
  PerformanceProfileId,
  SessionMode,
  VideoGenerationJob,
} from "../types/studio";
import { GlassCard, GlassChipPill, GlassGradientButton, StatusBadge } from "../components/GlassUI";

interface ProfileScreenProps {
  session: SessionMode;
  performanceProfile: PerformanceProfileId;
  onChangeProfile: (p: PerformanceProfileId) => void;
  longGenerationMode: boolean;
  onToggleLongGeneration: (enabled: boolean) => void;
  compatibilityReport: DeviceCompatibilityReport | null;
  jobs: VideoGenerationJob[];
  onBack: () => void;
  onOpenLogin: () => void;
  onOpenLocalModels: () => void;
  onOpenDeviceCompatibility: () => void;
  onToast: (msg: string) => void;
}

export function ProfileScreen({
  session,
  performanceProfile,
  onChangeProfile,
  longGenerationMode,
  onToggleLongGeneration,
  compatibilityReport,
  jobs,
  onBack,
  onOpenLogin,
  onOpenLocalModels,
  onOpenDeviceCompatibility,
  onToast,
}: ProfileScreenProps) {
  const handleRequestNotifications = async () => {
    if (typeof Notification === "undefined") {
      onToast("Browser notifications are not supported on this device.");
      return;
    }
    try {
      const res = await Notification.requestPermission();
      onToast(
        res === "granted"
          ? "Local task notifications enabled."
          : "Notification permission was not granted."
      );
    } catch {
      onToast("Could not request notification permission.");
    }
  };

  return (
    <div className="min-h-screen pb-14">
      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-4xl items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={onBack}
              aria-label="Back to studio"
              className="glass-chip flex h-9 w-9 cursor-pointer items-center justify-center rounded-xl text-ink-primary"
            >
              <ArrowLeft className="h-4 w-4" />
            </button>
            <div>
              <h1 className="font-display text-base font-bold text-ink-primary sm:text-lg">
                Mobile Engine Settings
              </h1>
              <p className="font-mono text-[10px] text-ink-muted">
                LUFASH 1.0.0 — MOBILE DEVICE ONLY
              </p>
            </div>
          </div>
          <GlassGradientButton size="sm" variant="subtle" onClick={onBack}>
            Studio
          </GlassGradientButton>
        </div>
      </header>

      <main className="mx-auto max-w-4xl space-y-5 px-4 pt-5 sm:px-6">
        <GlassCard>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <div className="flex h-11 w-11 items-center justify-center rounded-2xl border border-violet-200 bg-accent-container text-accent-violet">
                <User className="h-5 w-5" />
              </div>
              <div>
                <h2 className="font-display text-sm font-semibold text-ink-primary">
                  Local-Only Device Session
                </h2>
                <p className="font-mono text-[10px] text-ink-muted">
                  {session.kind === "guest" ? session.guestId : "Local Profile"} · Zero cloud sync
                </p>
              </div>
            </div>
            <GlassGradientButton size="sm" variant="subtle" onClick={onOpenLogin}>
              Account Options
            </GlassGradientButton>
          </div>
        </GlassCard>

        {/* Engine Phase Lock Card */}
        <GlassCard>
          <h2 className="font-display text-sm font-semibold text-ink-primary">Engine Status</h2>
          <div className="mt-3 grid gap-3 sm:grid-cols-2">
            <div className="glass-card-active rounded-2xl p-3.5">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <Smartphone className="h-4 w-4 text-accent-violet" />
                  <span className="font-display text-xs font-semibold text-ink-primary">
                    LUFASH 1.0.0 — MOBILE DEVICE
                  </span>
                </div>
                <StatusBadge tone="info">ACTIVE</StatusBadge>
              </div>
              <p className="mt-2 text-[11px] leading-relaxed text-ink-secondary">
                All checks, model verification, prompt analysis, and generation pipelines run
                strictly on-device. No server fallback.
              </p>
            </div>

            <div className="rounded-2xl border border-slate-200 bg-slate-50/75 p-3.5 opacity-70">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <Server className="h-4 w-4 text-ink-muted" />
                  <span className="font-display text-xs font-semibold text-ink-muted">
                    LUFASH 1.0.0 — SERVER
                  </span>
                </div>
                <StatusBadge tone="neutral">
                  <Lock className="h-2.5 w-2.5" /> DISABLED
                </StatusBadge>
              </div>
              <p className="mt-2 text-[11px] leading-relaxed text-ink-muted">
                Completely disabled during the Mobile-Only development phase.
              </p>
            </div>
          </div>
        </GlassCard>

        {/* Performance Profiles & Long Generation Mode */}
        <GlassCard className="space-y-4">
          <div>
            <h2 className="font-display text-sm font-semibold text-ink-primary">
              Automatic Performance Profile
            </h2>
            <p className="text-xs text-ink-secondary">
              Devices with 6 GB+ RAM may be considered for Enhanced mode, but RAM alone never
              guarantees compatibility or video quality.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            {PERFORMANCE_PROFILES.map((p) => (
              <GlassChipPill
                key={p.id}
                active={performanceProfile === p.id}
                onClick={() => onChangeProfile(p.id)}
              >
                {p.label} — {p.shortNote}
              </GlassChipPill>
            ))}
          </div>
          <label className="flex cursor-pointer items-start gap-2.5 rounded-xl bg-white/75 p-3 text-xs">
            <input
              type="checkbox"
              checked={longGenerationMode}
              onChange={(e) => onToggleLongGeneration(e.target.checked)}
              className="mt-0.5 h-4 w-4 rounded accent-accent-violet"
            />
            <div>
              <div className="font-semibold text-ink-primary">
                Long Generation Mode (60–90 min safe window)
              </div>
              <p className="mt-0.5 text-[11px] text-ink-secondary">
                Removes arbitrary short client timeouts and saves task settings locally. Completion
                is never guaranteed if device memory or thermals are insufficient.
              </p>
            </div>
          </label>
        </GlassCard>

        {/* Local Model Manager & Device Compatibility */}
        <div className="grid gap-4 sm:grid-cols-2">
          <GlassCard className="flex flex-col justify-between gap-3">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-accent-container text-accent-violet">
                <HardDrive className="h-5 w-5" />
              </div>
              <div>
                <h2 className="font-display text-sm font-semibold text-ink-primary">
                  Local Model Manager
                </h2>
                <p className="mt-1 text-xs text-ink-secondary">
                  Inspect architecture, RAM/storage needs, CPU/GPU notes, and SHA-256 weight
                  verification.
                </p>
              </div>
            </div>
            <GlassGradientButton size="sm" variant="subtle" onClick={onOpenLocalModels}>
              Open Model Manager
            </GlassGradientButton>
          </GlassCard>

          <GlassCard className="flex flex-col justify-between gap-3">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-glass-sky text-accent-blue">
                <Cpu className="h-5 w-5" />
              </div>
              <div>
                <h2 className="font-display text-sm font-semibold text-ink-primary">
                  Device Compatibility
                </h2>
                <p className="mt-1 text-xs text-ink-secondary">
                  {compatibilityReport
                    ? compatibilityReport.overallCompatibility.summary
                    : "Scan CPU, RAM, GPU, codecs, and runtime support."}
                </p>
              </div>
            </div>
            <GlassGradientButton size="sm" variant="subtle" onClick={onOpenDeviceCompatibility}>
              View Full Report
            </GlassGradientButton>
          </GlassCard>
        </div>

        {/* Notifications */}
        <GlassCard padding="sm" className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <Bell className="h-4 w-4 text-accent-violet" />
            <span className="text-xs font-semibold text-ink-primary">Local Task Alerts</span>
          </div>
          <GlassGradientButton
            size="sm"
            variant="subtle"
            onClick={() => void handleRequestNotifications()}
          >
            Enable Alerts
          </GlassGradientButton>
        </GlassCard>

        {/* Local History */}
        <GlassCard>
          <h2 className="font-display text-sm font-semibold text-ink-primary">
            Local Engine Preflight History ({jobs.length})
          </h2>
          {jobs.length === 0 ? (
            <p className="mt-2 text-xs text-ink-muted">No local tasks recorded yet.</p>
          ) : (
            <div className="mt-3 space-y-2">
              {jobs.slice(0, 6).map((job) => (
                <div
                  key={job.id}
                  className="rounded-xl border border-indigo-100 bg-white/75 p-3 text-xs"
                >
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge tone="warning">{job.status}</StatusBadge>
                    <span className="font-mono text-[10px] text-ink-muted">
                      {job.mode} · {job.durationSeconds}s · {job.resolution}
                    </span>
                  </div>
                  <p className="mt-1 truncate font-medium text-ink-primary">{job.prompt}</p>
                  {job.errorMessage && (
                    <p className="mt-0.5 text-[11px] text-status-error">{job.errorMessage}</p>
                  )}
                </div>
              ))}
            </div>
          )}
        </GlassCard>
      </main>
    </div>
  );
}
