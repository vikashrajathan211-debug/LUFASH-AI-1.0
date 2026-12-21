import { useRef, useState } from "react";
import {
  ArrowLeft,
  BookmarkCheck,
  CheckCircle2,
  Download,
  Maximize2,
  Pause,
  Play,
  RotateCcw,
  Sparkles,
} from "lucide-react";
import { VideoCreation } from "../types/studio";
import { getModeMeta } from "../data/videoModels";
import { GlassCard, GlassGradientButton, StatusBadge } from "../components/GlassUI";

interface VideoPreviewScreenProps {
  creation: VideoCreation;
  isSaved: boolean;
  onBack: () => void;
  onSave: (creation: VideoCreation) => void;
  onGenerateAgain: (creation: VideoCreation) => void;
}

export function VideoPreviewScreen({
  creation,
  isSaved,
  onBack,
  onSave,
  onGenerateAgain,
}: VideoPreviewScreenProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  const modeMeta = getModeMeta(creation.mode);
  const hasQcMetrics =
    creation.verifiedDurationSeconds != null ||
    creation.verifiedWidth != null ||
    creation.verifiedFps != null ||
    creation.verifiedHasAudio != null ||
    creation.temporalMotionScore != null;

  const togglePlay = () => {
    const el = videoRef.current;
    if (!el) return;
    if (el.paused) {
      void el.play().catch(() => setLoadError("Playback could not start."));
    } else {
      el.pause();
    }
  };

  const handleFullscreen = () => {
    const el = videoRef.current;
    if (!el) return;
    if (el.requestFullscreen) {
      void el.requestFullscreen();
    }
  };

  const retryLoad = () => {
    setLoadError(null);
    videoRef.current?.load();
  };

  return (
    <div className="min-h-screen pb-14">
      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <button
              type="button"
              onClick={onBack}
              aria-label="Back"
              className="glass-chip flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-xl text-ink-primary"
            >
              <ArrowLeft className="h-4 w-4" />
            </button>
            <div className="min-w-0">
              <h1 className="truncate font-display text-base font-bold text-ink-primary sm:text-lg">
                {creation.title}
              </h1>
              <p className="font-mono text-[10px] text-ink-muted">
                {modeMeta.title} · {creation.engineName}
              </p>
            </div>
          </div>
          <StatusBadge dot tone="success">
            VERIFIED OUTPUT
          </StatusBadge>
        </div>
      </header>

      <main className="mx-auto max-w-4xl space-y-5 px-4 pt-5 sm:px-6">
        {/* Crystal-Glass Bezel around Dark #0A0D14 Video Stage */}
        <GlassCard padding="sm">
          <div className="relative overflow-hidden rounded-2xl bg-video-stage">
            {loadError ? (
              <div className="flex aspect-video flex-col items-center justify-center gap-3 p-6 text-center text-white">
                <p className="text-sm font-semibold">{loadError}</p>
                <p className="max-w-sm text-xs text-slate-300">
                  Make sure your Lufash server is reachable and serving this job&apos;s MP4 stream.
                </p>
                <GlassGradientButton size="sm" onClick={retryLoad}>
                  <RotateCcw className="h-3.5 w-3.5" /> Retry Stream
                </GlassGradientButton>
              </div>
            ) : (
              <video
                ref={videoRef}
                src={creation.videoUrl}
                controls
                playsInline
                poster={creation.thumbnailUrl || undefined}
                onPlay={() => setIsPlaying(true)}
                onPause={() => setIsPlaying(false)}
                onError={() => setLoadError("Unable to load video stream from server.")}
                className="aspect-video w-full bg-video-stage object-contain"
              />
            )}
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-2 px-1">
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={togglePlay}
                className="glass-chip inline-flex cursor-pointer items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-semibold text-ink-primary"
              >
                {isPlaying ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
                {isPlaying ? "Pause" : "Play"}
              </button>
              <button
                type="button"
                onClick={handleFullscreen}
                className="glass-chip inline-flex cursor-pointer items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-semibold text-ink-primary"
              >
                <Maximize2 className="h-3.5 w-3.5" /> Fullscreen
              </button>
            </div>

            <div className="flex flex-wrap items-center gap-2 font-mono text-[10px] text-ink-muted">
              <span className="rounded-lg bg-white/80 px-2 py-1">
                {creation.durationSeconds}s
              </span>
              <span className="rounded-lg bg-white/80 px-2 py-1">{creation.aspectRatio}</span>
              <span className="rounded-lg bg-white/80 px-2 py-1">{creation.resolution}</span>
            </div>
          </div>
        </GlassCard>

        {/* Actions */}
        <div className="grid gap-2.5 sm:grid-cols-3">
          <a
            href={creation.videoUrl}
            download={creation.localFileName || `${creation.id}.mp4`}
            className="glass-btn-primary inline-flex items-center justify-center gap-2 rounded-xl px-4 py-2.5 font-display text-sm font-semibold"
          >
            <Download className="h-4 w-4" /> Download MP4
          </a>
          <GlassGradientButton
            variant={isSaved ? "success" : "subtle"}
            onClick={() => onSave(creation)}
          >
            <BookmarkCheck className="h-4 w-4" />
            {isSaved ? "Saved to Creations" : "Save to My Creations"}
          </GlassGradientButton>
          <GlassGradientButton variant="subtle" onClick={() => onGenerateAgain(creation)}>
            <Sparkles className="h-4 w-4" /> Generate Again
          </GlassGradientButton>
        </div>

        {/* Metadata Card */}
        <GlassCard>
          <h2 className="font-display text-sm font-semibold text-ink-primary">Shot Details</h2>
          <p className="mt-2 text-sm leading-relaxed text-ink-secondary">{creation.prompt}</p>
          <div className="mt-4 grid gap-2.5 sm:grid-cols-3">
            <div className="rounded-xl bg-white/75 p-3">
              <div className="font-mono text-[10px] text-ink-muted">CAMERA</div>
              <div className="mt-0.5 text-xs font-semibold text-ink-primary">
                {creation.cameraMovement || "Default"}
              </div>
            </div>
            <div className="rounded-xl bg-white/75 p-3">
              <div className="font-mono text-[10px] text-ink-muted">LIGHTING</div>
              <div className="mt-0.5 text-xs font-semibold text-ink-primary">
                {creation.lightingStyle || "Natural"}
              </div>
            </div>
            <div className="rounded-xl bg-white/75 p-3">
              <div className="font-mono text-[10px] text-ink-muted">ENGINE</div>
              <div className="mt-0.5 text-xs font-semibold text-ink-primary">
                {creation.engineName}
              </div>
            </div>
          </div>
        </GlassCard>

        {/* Quality Control Verification (only shown when real fields exist) */}
        {hasQcMetrics && (
          <GlassCard>
            <div className="flex items-center gap-2">
              <CheckCircle2 className="h-4 w-4 text-status-success" />
              <h2 className="font-display text-sm font-semibold text-ink-primary">
                Quality Control Verification
              </h2>
            </div>
            <div className="mt-3 grid grid-cols-2 gap-2.5 sm:grid-cols-4">
              {creation.verifiedDurationSeconds != null && (
                <div className="rounded-xl bg-white/75 p-2.5">
                  <div className="font-mono text-[10px] text-ink-muted">DURATION</div>
                  <div className="mt-0.5 font-mono text-xs font-semibold tabular-nums text-ink-primary">
                    {creation.verifiedDurationSeconds.toFixed(2)}s
                  </div>
                </div>
              )}
              {creation.verifiedWidth != null && creation.verifiedHeight != null && (
                <div className="rounded-xl bg-white/75 p-2.5">
                  <div className="font-mono text-[10px] text-ink-muted">DIMENSIONS</div>
                  <div className="mt-0.5 font-mono text-xs font-semibold tabular-nums text-ink-primary">
                    {creation.verifiedWidth}×{creation.verifiedHeight}
                  </div>
                </div>
              )}
              {creation.verifiedFps != null && (
                <div className="rounded-xl bg-white/75 p-2.5">
                  <div className="font-mono text-[10px] text-ink-muted">FRAME RATE</div>
                  <div className="mt-0.5 font-mono text-xs font-semibold tabular-nums text-ink-primary">
                    {creation.verifiedFps} fps
                  </div>
                </div>
              )}
              {creation.verifiedHasAudio != null && (
                <div className="rounded-xl bg-white/75 p-2.5">
                  <div className="font-mono text-[10px] text-ink-muted">AUDIO</div>
                  <div className="mt-0.5 font-mono text-xs font-semibold text-ink-primary">
                    {creation.verifiedHasAudio ? "Present" : "Silent"}
                  </div>
                </div>
              )}
            </div>
            {creation.qualityWarnings && creation.qualityWarnings.length > 0 && (
              <div className="mt-3 space-y-1.5">
                {creation.qualityWarnings.map((w) => (
                  <p
                    key={w}
                    className="rounded-lg bg-status-warning-bg px-2.5 py-1.5 text-xs text-status-warning"
                  >
                    {w}
                  </p>
                ))}
              </div>
            )}
          </GlassCard>
        )}
      </main>
    </div>
  );
}
