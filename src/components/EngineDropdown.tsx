import { useEffect, useRef, useState } from "react";
import { Check, ChevronDown, Lock, Server, Smartphone } from "lucide-react";
import {
  ENGINE_SERVER_ID,
  MOBILE_ONLY_PHASE,
  VIDEO_MODELS,
} from "../data/videoModels";
import { StatusBadge } from "./GlassUI";

interface EngineDropdownProps {
  selectedModelId: string;
  onSelectModel: (id: string) => void;
  mobileCompatibilityLabel: string;
}

export function EngineDropdown({
  selectedModelId,
  onSelectModel,
  mobileCompatibilityLabel,
}: EngineDropdownProps) {
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const active = VIDEO_MODELS.find((m) => m.id === selectedModelId) ?? VIDEO_MODELS[0];

  useEffect(() => {
    if (!open) return;
    const onOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    const onEsc = (e: KeyboardEvent) => {
      if (e.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", onOutside);
    window.addEventListener("keydown", onEsc);
    return () => {
      document.removeEventListener("mousedown", onOutside);
      window.removeEventListener("keydown", onEsc);
    };
  }, [open]);

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        aria-expanded={open}
        aria-haspopup="listbox"
        className="glass-card flex w-full cursor-pointer items-center justify-between gap-3 rounded-2xl px-4 py-3 text-left transition hover:brightness-[1.01]"
      >
        <div className="flex min-w-0 items-center gap-3">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl border border-violet-200 bg-accent-container text-accent-violet">
            <Smartphone className="h-4 w-4" />
          </div>
          <div className="min-w-0">
            <div className="font-mono text-[10px] font-semibold uppercase tracking-[0.08em] text-ink-muted">
              LUFASH 1.0.0 — MOBILE-ONLY ENGINE
            </div>
            <div className="truncate font-display text-sm font-semibold text-ink-primary">
              {active.displayName}
            </div>
          </div>
        </div>
        <div className="flex shrink-0 items-center gap-2">
          <StatusBadge dot tone="warning" className="hidden sm:inline-flex">
            {mobileCompatibilityLabel}
          </StatusBadge>
          <ChevronDown
            className={`h-4 w-4 text-ink-secondary transition-transform ${open ? "rotate-180" : ""}`}
          />
        </div>
      </button>

      {open && (
        <div
          role="listbox"
          aria-label="Lufash video engine"
          className="animate-glass-enter glass-card absolute left-0 right-0 top-[calc(100%+8px)] z-30 space-y-2 rounded-2xl p-2"
        >
          {VIDEO_MODELS.map((model) => {
            const isSelected = model.id === active.id;
            const isDisabled = Boolean(MOBILE_ONLY_PHASE && model.id === ENGINE_SERVER_ID);
            return (
              <button
                key={model.id}
                type="button"
                role="option"
                aria-selected={isSelected}
                aria-disabled={isDisabled}
                disabled={isDisabled}
                onClick={() => {
                  if (isDisabled) return;
                  onSelectModel(model.id);
                  setOpen(false);
                }}
                className={`flex w-full items-start justify-between gap-3 rounded-xl border p-3 text-left transition ${
                  isDisabled
                    ? "cursor-not-allowed border-slate-200/80 bg-slate-50/70 opacity-65"
                    : isSelected
                    ? "cursor-pointer border-accent-violet/45 bg-gradient-to-br from-white via-glass-lavender/60 to-glass-rose/55 shadow-sm"
                    : "cursor-pointer border-transparent bg-white/60 hover:border-indigo-200/70 hover:bg-white/90"
                }`}
              >
                <div className="flex min-w-0 items-start gap-3">
                  <div
                    className={`mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border ${
                      isDisabled
                        ? "border-slate-200 bg-slate-100 text-ink-muted"
                        : "border-violet-200 bg-accent-container text-accent-violet"
                    }`}
                  >
                    {isDisabled ? <Server className="h-4 w-4" /> : <Smartphone className="h-4 w-4" />}
                  </div>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-display text-sm font-semibold text-ink-primary">
                        {model.displayName}
                      </span>
                      {isDisabled ? (
                        <StatusBadge tone="neutral">
                          <Lock className="h-2.5 w-2.5" /> DISABLED IN THIS PHASE
                        </StatusBadge>
                      ) : (
                        <StatusBadge dot tone="warning">
                          {mobileCompatibilityLabel}
                        </StatusBadge>
                      )}
                    </div>
                    <p className="mt-1 text-xs leading-relaxed text-ink-secondary">
                      {model.description}
                    </p>
                  </div>
                </div>
                {!isDisabled && (
                  <span
                    className={`mt-1 flex h-5 w-5 shrink-0 items-center justify-center rounded-full border ${
                      isSelected
                        ? "border-accent-violet bg-accent-violet text-white"
                        : "border-slate-300 bg-white"
                    }`}
                  >
                    {isSelected && <Check className="h-3 w-3" />}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}
