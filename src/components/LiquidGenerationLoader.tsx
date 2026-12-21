import { useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, Clock, Loader2, Minimize2, XCircle } from "lucide-react";
import { PIPELINE_STAGES } from "../data/videoModels";
import { PipelineStageId } from "../types/studio";
import { GlassCard, GlassGradientButton, StatusBadge } from "./GlassUI";

interface LiquidOrbProps {
  size?: "sm" | "lg";
  state: "waiting" | "processing" | "completed" | "failed";
}

function LiquidOrb({ size = "sm", state }: LiquidOrbProps) {
  const outer = size === "lg" ? "h-28 w-28" : "h-12 w-12";
  const ringBg =
    state === "completed"
      ? "conic-gradient(from 0deg, #059669, #06b6d4, #2f7cf6, #059669)"
      : state === "failed"
      ? "conic-gradient(from 0deg, #dc2626, #d96cb8, #f97316, #dc2626)"
      : "conic-gradient(from 0deg, #2f7cf6, #7c3aed, #d96cb8, #06b6d4, #2f7cf6)";

  return (
    <div className={`relative flex shrink-0 items-center justify-center ${outer}`}>
      <span
        aria-hidden="true"
        className={`absolute inset-0 rounded-full opacity-85 ${
          state === "processing" || state === "waiting" ? "animate-orb-spin" : ""
        }`}
        style={{
          background: ringBg,
          WebkitMask:
            "radial-gradient(farthest-side, transparent calc(100% - 4px), #000 calc(100% - 3px))",
          mask:
            "radial-gradient(farthest-side, transparent calc(100% - 4px), #000 calc(100% - 3px))",
        }}
      />
      <div className="glass-logo-halo relative flex h-[80%] w-[80%] items-center justify-center rounded-full">
        {state === "completed" ? (
          <CheckCircle2 className={size === "lg" ? "h-9 w-9 text-status-success" : "h-5 w-5 text-status-success"} />
        ) : state === "failed" ? (
          <AlertCircle className={size === "lg" ? "h-9 w-9 text-status-error" : "h-5 w-5 text-status-error"} />
        ) : (
          <Loader2
            className={`animate-spin text-accent-violet ${size === "lg" ? "h-8 w-8" : "h-5 w-5"}`}
          />
        )}
      </div>
    </div>
  );
}

interface LiquidGenerationCardProps {
  statusLabel: string;
  stage: string;
  jobId: string;
  progressPercent: number | null;
  startedAtMillis: number;
  connectionWarning?: string | null;
  onExpand: () => void;
  onCancel: () => void;
}

export function LiquidGenerationCard({
  statusLabel,
  stage,
  jobId,
  progressPercent,
  startedAtMillis,
  connectionWarning,
  onExpand,
  onCancel,
}: LiquidGenerationCardProps) {
  const [elapsedSec, setElapsedSec] = useState(0);

  useEffect(() => {
    const tick = () => setElapsedSec(Math.max(0, Math.floor((Date.now() - startedAtMillis) / 1000)));
    tick();
    const id = window.setInterval(tick, 1000);
    return () => window.clearInterval(id);
  }, [startedAtMillis]);

  return (
    <GlassCard variant="active" className="animate-glass-enter">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <LiquidOrb size="sm" state="processing" />
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <StatusBadge dot tone="info">
                {stage || "CHECKING DEVICE"}
              </StatusBadge>
              <span className="inline-flex items-center gap-1 font-mono text-[11px] tabular-nums text-ink-muted">
                <Clock className="h-3 w-3" /> {elapsedSec}s
              </span>
            </div>
            <p className="mt-1 truncate text-sm font-semibold text-ink-primary">{statusLabel}</p>
            <p className="truncate font-mono text-[10px] text-ink-muted">Local task: {jobId}</p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <GlassGradientButton size="sm" variant="subtle" onClick={onExpand}>
            View Stages
          </GlassGradientButton>
          <button
            type="button"
            onClick={onCancel}
            className="glass-chip flex cursor-pointer items-center gap-1 rounded-xl px-2.5 py-2 text-xs font-semibold text-status-error"
          >
            <XCircle className="h-3.5 w-3.5" /> Stop
          </button>
        </div>
      </div>

      {progressPercent != null && (
        <div className="mt-3">
          <div className="mb-1 flex justify-between font-mono text-[10px] text-ink-secondary">
            <span>Verified runtime progress</span>
            <span className="tabular-nums">{Math.round(progressPercent)}%</span>
          </div>
          <div className="h-2 w-full overflow-hidden rounded-full bg-indigo-100/80">
            <div
              className="h-full rounded-full bg-gradient-to-r from-accent-blue via-accent-violet to-accent-pink transition-all duration-300"
              style={{ width: `${Math.max(2, Math.min(100, progressPercent))}%` }}
            />
          </div>
        </div>
      )}

      {connectionWarning && (
        <p className="mt-2 rounded-lg bg-status-warning-bg px-2.5 py-1.5 text-xs text-status-warning">
          {connectionWarning}
        </p>
      )}
    </GlassCard>
  );
}

interface CinematicVideoLoadingScreenProps {
  open: boolean;
  jobId: string;
  stage: string;
  stageId?: PipelineStageId;
  statusMessage: string;
  engineName: string;
  progressPercent: number | null;
  estimatedRemainingSeconds: number | null;
  startedAtMillis: number;
  connectionWarning?: string | null;
  onMinimize: () => void;
  onCancel: () => void;
}

export function CinematicVideoLoadingScreen({
  open,
  jobId,
  stage,
  stageId,
  statusMessage,
  engineName,
  progressPercent,
  estimatedRemainingSeconds,
  startedAtMillis,
  connectionWarning,
  onMinimize,
  onCancel,
}: CinematicVideoLoadingScreenProps) {
  const [elapsedSec, setElapsedSec] = useState(0);

  useEffect(() => {
    if (!open) return;
    const tick = () => setElapsedSec(Math.max(0, Math.floor((Date.now() - startedAtMillis) / 1000)));
    tick();
    const id = window.setInterval(tick, 1000);
    return () => window.clearInterval(id);
  }, [open, startedAtMillis]);

  if (!open) return null;

  const activeIdx = Math.max(
    0,
    PIPELINE_STAGES.findIndex((s) => s.id === stageId)
  );

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Local video generation pipeline"
      className="fixed inset-0 z-50 flex items-center justify-center bg-glass-pearl/85 p-4 backdrop-blur-xl"
    >
      <div className="animate-glass-enter glass-card w-full max-w-lg rounded-3xl p-6 text-center sm:p-7">
        <div className="flex justify-center">
          <LiquidOrb size="lg" state="processing" />
        </div>

        <div className="mt-4 flex items-center justify-center gap-2">
          <StatusBadge dot tone="info">
            {stage || PIPELINE_STAGES[activeIdx].label}
          </StatusBadge>
          <span className="font-mono text-xs tabular-nums text-ink-muted">
            {elapsedSec}s elapsed
          </span>
        </div>

        <h2 className="mt-3 font-display text-lg font-semibold text-ink-primary">
          {statusMessage || "Checking local device and runtime…"}
        </h2>
        <p className="mt-1 font-mono text-[11px] text-ink-muted">
          {engineName} · Local task {jobId}
        </p>

        {progressPercent != null ? (
          <div className="mt-4 text-left">
            <div className="mb-1.5 flex items-center justify-between font-mono text-xs text-ink-secondary">
              <span>Verified runtime progress</span>
              <span className="font-semibold tabular-nums text-accent-violet">
                {Math.round(progressPercent)}%
              </span>
            </div>
            <div className="h-2.5 w-full overflow-hidden rounded-full bg-indigo-100">
              <div
                className="h-full rounded-full bg-gradient-to-r from-accent-blue via-accent-violet to-accent-pink transition-all duration-300"
                style={{ width: `${Math.max(2, Math.min(100, progressPercent))}%` }}
              />
            </div>
            {estimatedRemainingSeconds != null && (
              <p className="mt-1.5 text-center font-mono text-[11px] text-ink-muted">
                Estimated remaining: ~{Math.max(1, Math.round(estimatedRemainingSeconds))}s
              </p>
            )}
          </div>
        ) : (
          <p className="mt-3 rounded-xl bg-glass-cool/80 px-3 py-2 text-xs text-ink-secondary">
            Showing real pipeline stage only — no fabricated percentages.
          </p>
        )}

        {/* Exact 8 Genuine Local Pipeline Stages */}
        <div className="mt-5 grid grid-cols-1 gap-1.5 text-left sm:grid-cols-2">
          {PIPELINE_STAGES.map((st, idx) => {
            const done = idx < activeIdx;
            const current = idx === activeIdx;
            return (
              <div
                key={st.id}
                className={`flex items-center gap-2 rounded-xl border px-2.5 py-1.5 text-[11px] font-medium ${
                  done
                    ? "border-emerald-200 bg-status-success-bg/80 text-status-success"
                    : current
                    ? "border-accent-violet/50 bg-accent-container text-accent-violet"
                    : "border-slate-200/80 bg-white/60 text-ink-muted"
                }`}
              >
                <span className="font-mono text-[10px] font-semibold">{st.order}.</span>
                <span className="truncate">{st.label}</span>
              </div>
            );
          })}
        </div>

        {connectionWarning && (
          <p className="mt-3 rounded-xl bg-status-warning-bg px-3 py-2 text-xs text-status-warning">
            {connectionWarning}
          </p>
        )}

        <div className="mt-5 flex flex-wrap items-center justify-center gap-2.5">
          <GlassGradientButton variant="subtle" onClick={onMinimize}>
            <Minimize2 className="h-4 w-4" /> Continue in Background
          </GlassGradientButton>
          <button
            type="button"
            onClick={onCancel}
            className="glass-chip inline-flex cursor-pointer items-center gap-1.5 rounded-xl px-4 py-2.5 text-sm font-semibold text-status-error"
          >
            <XCircle className="h-4 w-4" /> Stop & Cancel
          </button>
        </div>
      </div>
    </div>
  );
}
