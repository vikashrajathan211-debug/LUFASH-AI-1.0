import { useState } from "react";
import { ArrowLeft, Download, Film, Play, ShieldAlert, Trash2 } from "lucide-react";
import { SessionMode, VideoCreation } from "../types/studio";
import { getModeMeta } from "../data/videoModels";
import {
  GlassCard,
  GlassGradientButton,
  GlassModal,
  StatusBadge,
} from "../components/GlassUI";

interface CreationsScreenProps {
  session: SessionMode;
  creations: VideoCreation[];
  onBack: () => void;
  onPlay: (creation: VideoCreation) => void;
  onDelete: (id: string) => void;
  onSignIn: () => void;
}

export function CreationsScreen({
  session,
  creations,
  onBack,
  onPlay,
  onDelete,
  onSignIn,
}: CreationsScreenProps) {
  const [confirmDelete, setConfirmDelete] = useState<VideoCreation | null>(null);

  return (
    <div className="min-h-screen pb-14">
      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-3 px-4 py-3 sm:px-6">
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
                My Creations
              </h1>
              <p className="font-mono text-[10px] text-ink-muted">
                {creations.length} saved video{creations.length === 1 ? "" : "s"}
              </p>
            </div>
          </div>
          <GlassGradientButton size="sm" variant="subtle" onClick={onBack}>
            Back to Studio
          </GlassGradientButton>
        </div>
      </header>

      <main className="mx-auto max-w-5xl space-y-5 px-4 pt-5 sm:px-6">
        {session.kind === "guest" && (
          <GlassCard padding="sm" className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-start gap-2.5">
              <div className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-accent-container text-accent-violet">
                <ShieldAlert className="h-4 w-4" />
              </div>
              <div>
                <h2 className="font-display text-xs font-semibold text-ink-primary">
                  Guest Library (Local Browser Storage)
                </h2>
                <p className="text-xs text-ink-secondary">
                  Videos created in Guest Mode stay stored in this browser until you sign in.
                </p>
              </div>
            </div>
            <GlassGradientButton size="sm" onClick={onSignIn}>
              Back Up & Sign In
            </GlassGradientButton>
          </GlassCard>
        )}

        {creations.length === 0 ? (
          <GlassCard className="flex flex-col items-center py-10 text-center">
            <div className="overflow-hidden rounded-2xl border border-indigo-100 bg-white shadow-sm">
              <img
                src="/assets/img_empty_creations.jpg"
                alt="Empty creations library"
                className="h-48 w-72 object-cover sm:h-56 sm:w-80"
                referrerPolicy="no-referrer"
              />
            </div>
            <h2 className="mt-5 font-display text-lg font-semibold text-ink-primary">
              No creations yet
            </h2>
            <p className="mt-1.5 max-w-md text-sm text-ink-secondary">
              Connect a self-hosted LUFASH 1.0.0 — SERVER to render and save real AI videos here.
            </p>
            <GlassGradientButton className="mt-5" onClick={onBack}>
              <Film className="h-4 w-4" /> Open Studio Workspace
            </GlassGradientButton>
          </GlassCard>
        ) : (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {creations.map((item) => {
              const modeMeta = getModeMeta(item.mode);
              return (
                <GlassCard key={item.id} padding="sm" className="flex flex-col gap-3">
                  <button
                    type="button"
                    onClick={() => onPlay(item)}
                    className="group relative flex h-40 w-full cursor-pointer items-center justify-center overflow-hidden rounded-xl bg-video-stage"
                  >
                    {item.thumbnailUrl ? (
                      <img
                        src={item.thumbnailUrl}
                        alt={item.title}
                        className="h-full w-full object-cover opacity-85 transition group-hover:scale-[1.03]"
                      />
                    ) : (
                      <Film className="h-10 w-10 text-white/40" />
                    )}
                    <span className="absolute flex h-11 w-11 items-center justify-center rounded-full bg-white/90 text-accent-violet shadow-lg transition group-hover:scale-110">
                      <Play className="ml-0.5 h-5 w-5" />
                    </span>
                    <span className="absolute bottom-2 right-2 rounded-md bg-black/70 px-1.5 py-0.5 font-mono text-[10px] text-white">
                      {item.durationSeconds}s · {item.resolution}
                    </span>
                  </button>

                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <StatusBadge tone="info">{modeMeta.shortTitle}</StatusBadge>
                      <span className="font-mono text-[10px] text-ink-muted">
                        {item.aspectRatio}
                      </span>
                    </div>
                    <h3 className="mt-1.5 truncate font-display text-sm font-semibold text-ink-primary">
                      {item.title}
                    </h3>
                    <p className="mt-1 line-clamp-2 text-xs text-ink-secondary">{item.prompt}</p>
                  </div>

                  <div className="flex items-center justify-between gap-2 border-t border-indigo-100/70 pt-2.5">
                    <button
                      type="button"
                      onClick={() => onPlay(item)}
                      className="glass-chip inline-flex flex-1 cursor-pointer items-center justify-center gap-1.5 rounded-xl px-2.5 py-1.5 text-xs font-semibold text-accent-violet"
                    >
                      <Play className="h-3.5 w-3.5" /> Play
                    </button>
                    {item.videoUrl && (
                      <a
                        href={item.videoUrl}
                        download={item.localFileName || `${item.id}.mp4`}
                        className="glass-chip flex h-8 w-8 items-center justify-center rounded-xl text-ink-secondary"
                        aria-label={`Download ${item.title}`}
                      >
                        <Download className="h-3.5 w-3.5" />
                      </a>
                    )}
                    <button
                      type="button"
                      onClick={() => setConfirmDelete(item)}
                      aria-label={`Delete ${item.title}`}
                      className="glass-chip flex h-8 w-8 cursor-pointer items-center justify-center rounded-xl text-status-error"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </GlassCard>
              );
            })}
          </div>
        )}
      </main>

      <GlassModal
        open={Boolean(confirmDelete)}
        title="Delete Creation"
        subtitle={confirmDelete?.title}
        onClose={() => setConfirmDelete(null)}
      >
        <p className="text-xs leading-relaxed text-ink-secondary">
          Remove this video entry from your local library? This cannot be undone.
        </p>
        <div className="mt-4 flex justify-end gap-2">
          <GlassGradientButton
            size="sm"
            variant="subtle"
            onClick={() => setConfirmDelete(null)}
          >
            Cancel
          </GlassGradientButton>
          <button
            type="button"
            onClick={() => {
              if (confirmDelete) onDelete(confirmDelete.id);
              setConfirmDelete(null);
            }}
            className="cursor-pointer rounded-xl bg-status-error px-4 py-2 font-display text-xs font-semibold text-white transition hover:brightness-105"
          >
            Delete
          </button>
        </div>
      </GlassModal>
    </div>
  );
}
