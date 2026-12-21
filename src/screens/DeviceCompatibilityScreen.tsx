import {
  ArrowLeft,
  BatteryCharging,
  CheckCircle2,
  Cpu,
  RefreshCw,
  ShieldCheck,
  Thermometer,
  XCircle,
} from "lucide-react";
import { CompatibilityStatus, DeviceCompatibilityReport } from "../types/studio";
import { GlassCard, GlassGradientButton, StatusBadge } from "../components/GlassUI";

interface DeviceCompatibilityScreenProps {
  report: DeviceCompatibilityReport | null;
  scanning: boolean;
  onRescan: () => void;
  onBack: () => void;
}

function statusToTone(status: CompatibilityStatus): "success" | "warning" | "error" {
  return status === "COMPATIBLE" ? "success" : status === "LIMITED" ? "warning" : "error";
}

export function DeviceCompatibilityScreen({
  report,
  scanning,
  onRescan,
  onBack,
}: DeviceCompatibilityScreenProps) {
  const sections = report
    ? [
        report.deviceDetected,
        report.platformCompatibility,
        report.screenCompatibility,
        report.memoryStatus,
        report.graphicsCompatibility,
        report.videoPlaybackCompatibility,
        report.storageStatus,
      ]
    : [];

  return (
    <div className="min-h-screen pb-14">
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
                Universal Device Compatibility
              </h1>
              <p className="font-mono text-[10px] text-ink-muted">
                Capability-Based Scan (No Brand Hardcoding)
              </p>
            </div>
          </div>
          <GlassGradientButton size="sm" onClick={onRescan} disabled={scanning}>
            <RefreshCw className={`h-3.5 w-3.5 ${scanning ? "animate-spin" : ""}`} />
            {scanning ? "Scanning…" : "Scan Device"}
          </GlassGradientButton>
        </div>
      </header>

      <main className="mx-auto max-w-4xl space-y-5 px-4 pt-5 sm:px-6">
        {!report ? (
          <GlassCard className="py-10 text-center">
            <p className="text-sm text-ink-secondary">Running local hardware scan…</p>
          </GlassCard>
        ) : (
          <>
            <GlassCard variant="active">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <StatusBadge dot tone={statusToTone(report.overallCompatibility.status)}>
                    {report.overallCompatibility.status}
                  </StatusBadge>
                  <h2 className="mt-2 font-display text-lg font-semibold text-ink-primary">
                    {report.overallCompatibility.summary}
                  </h2>
                  <p className="mt-1 text-xs leading-relaxed text-ink-secondary">
                    {report.overallCompatibility.detail}
                  </p>
                </div>
                <div className="text-right font-mono text-[10px] text-ink-muted">
                  <div>Recommended Profile: {report.raw.recommendedProfile}</div>
                  <div className="mt-0.5">Network: {report.network.label}</div>
                </div>
              </div>
              <p className="mt-3 rounded-xl bg-white/70 px-3 py-2 text-[11px] text-ink-secondary">
                Detected dynamically across OPPO, Samsung, OnePlus, Xiaomi, Redmi, Realme, Vivo,
                Motorola, Google Pixel, and all other devices — never hardcoded by brand name.
              </p>
            </GlassCard>

            {/* Battery & Thermal */}
            <div className="grid gap-3 sm:grid-cols-2">
              <GlassCard padding="sm">
                <div className="flex items-center gap-2 font-display text-xs font-semibold text-ink-primary">
                  <BatteryCharging className="h-4 w-4 text-accent-blue" /> Battery Status
                </div>
                <p className="mt-1.5 text-sm font-semibold text-ink-primary">
                  {report.thermalBattery.batteryApiSupported &&
                  report.thermalBattery.batteryLevelPercent != null
                    ? `${report.thermalBattery.batteryLevelPercent}% · ${
                        report.thermalBattery.isCharging ? "Charging" : "Discharging"
                      }`
                    : "Battery API unavailable in this browser"}
                </p>
                {report.thermalBattery.warning && (
                  <p className="mt-1 text-[11px] text-status-warning">
                    {report.thermalBattery.warning}
                  </p>
                )}
              </GlassCard>
              <GlassCard padding="sm">
                <div className="flex items-center gap-2 font-display text-xs font-semibold text-ink-primary">
                  <Thermometer className="h-4 w-4 text-accent-violet" /> Thermal Protection
                </div>
                <p className="mt-1.5 text-xs leading-relaxed text-ink-secondary">
                  {report.thermalBattery.thermalStateLabel}
                </p>
              </GlassCard>
            </div>

            {/* 7 Diagnostic Sections */}
            <div className="grid gap-3 sm:grid-cols-2">
              {sections.map((section) => (
                <GlassCard key={section.title} padding="sm">
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="font-display text-xs font-semibold text-ink-primary">
                      {section.title}
                    </h3>
                    <StatusBadge dot tone={statusToTone(section.status)}>
                      {section.status}
                    </StatusBadge>
                  </div>
                  <p className="mt-1.5 text-sm font-semibold text-ink-primary">{section.summary}</p>
                  <p className="mt-1 text-xs leading-relaxed text-ink-secondary">{section.detail}</p>
                </GlassCard>
              ))}
            </div>

            {/* Local AI Runtime Evaluation Matrix */}
            <GlassCard>
              <div className="flex items-center gap-2">
                <Cpu className="h-4 w-4 text-accent-violet" />
                <h2 className="font-display text-sm font-semibold text-ink-primary">
                  Local AI Runtime Evaluation Matrix
                </h2>
              </div>
              <div className="mt-3 space-y-2">
                {report.runtimeEvaluations.map((rt) => (
                  <div
                    key={rt.id}
                    className="rounded-xl border border-indigo-100 bg-white/75 p-3 text-xs"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="font-display font-semibold text-ink-primary">{rt.label}</span>
                      <StatusBadge dot tone={statusToTone(rt.status)}>
                        {rt.status}
                      </StatusBadge>
                    </div>
                    <p className="mt-1 font-medium text-ink-primary">{rt.summary}</p>
                    <p className="mt-0.5 text-[11px] text-ink-secondary">{rt.note}</p>
                  </div>
                ))}
              </div>
            </GlassCard>

            {/* Video Codecs */}
            <GlassCard>
              <h2 className="font-display text-sm font-semibold text-ink-primary">
                Video Codec Playback Support
              </h2>
              <div className="mt-3 flex flex-wrap gap-2">
                {report.codecs.map((codec) => (
                  <div
                    key={codec.mime}
                    className={`inline-flex items-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-semibold ${
                      codec.isSupported
                        ? "border-emerald-200 bg-status-success-bg/80 text-status-success"
                        : "border-slate-200 bg-white/70 text-ink-muted"
                    }`}
                  >
                    {codec.isSupported ? (
                      <CheckCircle2 className="h-3.5 w-3.5" />
                    ) : (
                      <XCircle className="h-3.5 w-3.5" />
                    )}
                    <span>{codec.label}</span>
                  </div>
                ))}
              </div>
            </GlassCard>

            {/* Adaptations & Limitations */}
            <div className="grid gap-4 sm:grid-cols-2">
              <GlassCard padding="sm">
                <h3 className="font-display text-xs font-semibold text-ink-primary">
                  Applied Adaptations
                </h3>
                <ul className="mt-2 space-y-1.5 text-xs text-ink-secondary">
                  {report.adaptationsApplied.map((a) => (
                    <li key={a}>• {a}</li>
                  ))}
                </ul>
              </GlassCard>
              <GlassCard padding="sm">
                <h3 className="font-display text-xs font-semibold text-ink-primary">
                  Verified Limitations
                </h3>
                <ul className="mt-2 space-y-1.5 text-xs text-ink-secondary">
                  {report.limitations.map((l) => (
                    <li key={l}>• {l}</li>
                  ))}
                </ul>
              </GlassCard>
            </div>

            <GlassCard padding="sm" className="flex items-start gap-2.5">
              <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-status-success" />
              <p className="text-xs leading-relaxed text-ink-secondary">
                All device diagnostics execute strictly offline in your browser. Zero hardware data
                is sent to any server.
              </p>
            </GlassCard>
          </>
        )}
      </main>
    </div>
  );
}
