import { useRef, useState } from "react";
import { Aperture, Camera, ChevronDown, ChevronLeft, ChevronRight, Film, Focus, Frame } from "lucide-react";
import {
  CINEMA_CAMERAS,
  CINEMA_LENSES,
  CINEMA_LENS_PRESETS,
  closestCinemaLensPreset,
  findCinemaCamera,
  findCinemaLens,
} from "../data/cinemaGearCatalog";
import { MOTION_AND_OPTICS_PRESETS } from "../data/videoModels";
import { GlassCard, GlassChipPill, StatusBadge } from "./GlassUI";

export interface CinemaModeConfig {
  enabled: boolean;
  lensId: string;
  focalMm: string;
  cameraId: string;
  apertureLook: string;
  focusBehavior: string;
  framingPreset: string;
}

interface CinemaModeSectionProps {
  config: CinemaModeConfig;
  onChange: (next: CinemaModeConfig) => void;
}

function GearPhoto({
  src,
  alt,
  darkBackdrop = false,
  placeholderLabel,
}: {
  src: string | null;
  alt: string;
  darkBackdrop?: boolean;
  placeholderLabel: string;
}) {
  const [failed, setFailed] = useState(false);

  if (!src || failed) {
    return (
      <div className="flex h-36 w-full flex-col items-center justify-center gap-1.5 rounded-xl border border-dashed border-indigo-200 bg-gradient-to-br from-glass-cool via-white to-glass-lavender/60 px-3 text-center">
        <Film className="h-7 w-7 text-accent-violet/70" />
        <span className="font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-secondary">
          {placeholderLabel}
        </span>
      </div>
    );
  }

  return (
    <div
      className={`flex h-36 w-full items-center justify-center overflow-hidden rounded-xl border p-2.5 ${
        darkBackdrop
          ? "border-slate-800 bg-video-stage"
          : "border-slate-200/70 bg-white"
      }`}
    >
      <img
        src={src}
        alt={alt}
        loading="lazy"
        referrerPolicy="no-referrer"
        onError={() => setFailed(true)}
        className="max-h-full max-w-full object-contain"
      />
    </div>
  );
}

function FovConeSvg({ fovDegrees, active }: { fovDegrees: number; active: boolean }) {
  const halfAngleRad = ((Math.min(120, Math.max(12, fovDegrees)) / 2) * Math.PI) / 180;
  const spread = Math.sin(halfAngleRad) * 20;
  const stroke = active ? "#7c3aed" : "#64748b";
  const fill = active ? "rgba(124, 58, 237, 0.16)" : "rgba(100, 116, 139, 0.08)";
  return (
    <svg width="46" height="28" viewBox="0 0 46 28" aria-hidden="true" className="shrink-0">
      <polygon points={`4,14 40,${14 - spread} 40,${14 + spread}`} fill={fill} stroke={stroke} strokeWidth="1.2" />
      <circle cx="4" cy="14" r="2.2" fill={stroke} />
    </svg>
  );
}

export function CinemaModeSection({ config, onChange }: CinemaModeSectionProps) {
  const [expanded, setExpanded] = useState(false);
  const lensTrackRef = useRef<HTMLDivElement | null>(null);
  const camTrackRef = useRef<HTMLDivElement | null>(null);

  const selectedLens = findCinemaLens(config.lensId) ?? CINEMA_LENSES[0];
  const selectedCam = findCinemaCamera(config.cameraId) ?? CINEMA_CAMERAS[0];
  const closestPreset = closestCinemaLensPreset(Number(config.focalMm) || 35);

  const scrollTrack = (ref: React.RefObject<HTMLDivElement | null>, dir: -1 | 1) => {
    const el = ref.current;
    if (!el) return;
    el.scrollBy({ left: dir * 280, behavior: "smooth" });
  };

  return (
    <GlassCard variant={config.enabled ? "active" : "default"} padding="none" className="overflow-hidden">
      <div className="flex flex-wrap items-center justify-between gap-3 px-4 py-3.5 sm:px-5">
        <button
          type="button"
          onClick={() => setExpanded((prev) => !prev)}
          className="flex min-w-0 flex-1 cursor-pointer items-center gap-3 text-left"
          aria-expanded={expanded}
        >
          <div
            className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl border ${
              config.enabled
                ? "border-violet-300 bg-accent-container text-accent-violet"
                : "border-slate-200 bg-white/80 text-ink-secondary"
            }`}
          >
            <Aperture className="h-4 w-4" />
          </div>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-display text-sm font-semibold text-ink-primary">
                Cinema Mode
              </span>
              <StatusBadge tone={config.enabled ? "info" : "neutral"}>
                {config.enabled ? "ACTIVE" : "OPTIONAL"}
              </StatusBadge>
            </div>
            <p className="truncate text-xs text-ink-secondary">
              {selectedCam.brand} {selectedCam.model} · {selectedLens.brand} {selectedLens.model} ·{" "}
              {config.focalMm}mm
            </p>
          </div>
        </button>

        <div className="flex items-center gap-2">
          <button
            type="button"
            role="switch"
            aria-checked={config.enabled}
            aria-label="Toggle Cinema Mode"
            onClick={() => {
              const nextEnabled = !config.enabled;
              onChange({ ...config, enabled: nextEnabled });
              if (nextEnabled) setExpanded(true);
            }}
            className={`relative h-6 w-11 cursor-pointer rounded-full border transition ${
              config.enabled
                ? "border-accent-violet bg-gradient-to-r from-accent-blue to-accent-violet"
                : "border-slate-300 bg-slate-200/80"
            }`}
          >
            <span
              className={`absolute top-0.5 h-4.5 w-4.5 rounded-full bg-white shadow transition-transform ${
                config.enabled ? "translate-x-5" : "translate-x-0.5"
              }`}
            />
          </button>
          <button
            type="button"
            onClick={() => setExpanded((prev) => !prev)}
            aria-label={expanded ? "Collapse Cinema Mode" : "Expand Cinema Mode"}
            className="glass-chip flex h-8 w-8 cursor-pointer items-center justify-center rounded-xl text-ink-secondary"
          >
            <ChevronDown className={`h-4 w-4 transition-transform ${expanded ? "rotate-180" : ""}`} />
          </button>
        </div>
      </div>

      {expanded && (
        <div className="space-y-5 border-t border-indigo-100/80 px-4 pb-5 pt-4 sm:px-5">
          {/* Active Optics Summary Strip */}
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-indigo-100 bg-white/75 px-3.5 py-2.5 text-xs">
            <div className="flex flex-wrap items-center gap-2 text-ink-primary">
              <span className="font-mono text-[10px] font-semibold uppercase tracking-wider text-accent-violet">
                RIG
              </span>
              <span className="font-semibold">
                {selectedCam.brand} {selectedCam.model}
              </span>
              <span className="text-ink-muted">+</span>
              <span className="font-semibold">
                {selectedLens.brand} {selectedLens.model} ({config.focalMm}mm)
              </span>
            </div>
            <span className="font-mono text-[10px] text-ink-muted">
              {closestPreset.fovDegrees}° FOV · {selectedLens.tStopLabel}
            </span>
          </div>

          {/* Camera Lenses Carousel */}
          <div>
            <div className="mb-2.5 flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Aperture className="h-3.5 w-3.5 text-accent-violet" />
                <h4 className="font-display text-xs font-semibold uppercase tracking-[0.06em] text-ink-primary">
                  Camera Lenses ({CINEMA_LENSES.length})
                </h4>
              </div>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => scrollTrack(lensTrackRef, -1)}
                  aria-label="Scroll lenses left"
                  className="glass-chip flex h-7 w-7 cursor-pointer items-center justify-center rounded-lg"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => scrollTrack(lensTrackRef, 1)}
                  aria-label="Scroll lenses right"
                  className="glass-chip flex h-7 w-7 cursor-pointer items-center justify-center rounded-lg"
                >
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>

            <div
              ref={lensTrackRef}
              className="no-scrollbar flex snap-x snap-mandatory gap-3 overflow-x-auto pb-2"
            >
              {CINEMA_LENSES.map((lens) => {
                const isSelected = lens.id === config.lensId;
                return (
                  <div
                    key={lens.id}
                    role="button"
                    tabIndex={0}
                    onClick={() =>
                      onChange({
                        ...config,
                        enabled: true,
                        lensId: lens.id,
                        focalMm: String(lens.primaryFocalMm),
                      })
                    }
                    onKeyDown={(e) => {
                      if (e.key === "Enter" || e.key === " ") {
                        e.preventDefault();
                        onChange({
                          ...config,
                          enabled: true,
                          lensId: lens.id,
                          focalMm: String(lens.primaryFocalMm),
                        });
                      }
                    }}
                    className={`w-[235px] shrink-0 cursor-pointer snap-start rounded-2xl border p-3 transition ${
                      isSelected
                        ? "border-accent-violet/60 bg-gradient-to-br from-white via-glass-lavender/65 to-glass-rose/50 shadow-md"
                        : "border-white/90 bg-white/75 hover:border-indigo-200 hover:bg-white/95"
                    }`}
                  >
                    <GearPhoto
                      src={lens.photoUrl}
                      alt={`${lens.brand} ${lens.model} ${lens.photographedLabel}`}
                      darkBackdrop={lens.darkPhotoBackdrop}
                      placeholderLabel={`${lens.brand} ${lens.model}`}
                    />
                    <div className="mt-2.5 flex items-start justify-between gap-2">
                      <div>
                        <div className="font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                          {lens.brand}
                        </div>
                        <div className="font-display text-sm font-semibold text-ink-primary">
                          {lens.model}
                        </div>
                      </div>
                      <span className="rounded-md bg-glass-cool px-1.5 py-0.5 font-mono text-[10px] font-semibold text-accent-blue">
                        {lens.tStopLabel}
                      </span>
                    </div>
                    <p className="mt-1 text-[11px] text-ink-secondary">
                      {lens.photographedLabel} · {lens.formatLabel}
                    </p>
                    <div className="no-scrollbar mt-2 flex gap-1 overflow-x-auto pb-0.5">
                      {lens.availableFocalLengthsMm.slice(0, 7).map((mm) => {
                        const focalActive = isSelected && Number(config.focalMm) === mm;
                        return (
                          <button
                            key={mm}
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              onChange({
                                ...config,
                                enabled: true,
                                lensId: lens.id,
                                focalMm: String(mm),
                              });
                            }}
                            className={`cursor-pointer rounded-md border px-1.5 py-0.5 font-mono text-[10px] font-medium transition ${
                              focalActive
                                ? "border-accent-violet bg-accent-violet text-white"
                                : "border-slate-200 bg-white/85 text-ink-secondary hover:border-violet-300"
                            }`}
                          >
                            {mm}
                          </button>
                        );
                      })}
                    </div>
                    <p className="mt-1.5 truncate text-[10px] text-ink-muted">
                      {lens.sourceAttribution}
                    </p>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Professional Cinema Cameras Carousel */}
          <div>
            <div className="mb-2.5 flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Camera className="h-3.5 w-3.5 text-accent-blue" />
                <h4 className="font-display text-xs font-semibold uppercase tracking-[0.06em] text-ink-primary">
                  Cinema Cameras ({CINEMA_CAMERAS.length})
                </h4>
              </div>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => scrollTrack(camTrackRef, -1)}
                  aria-label="Scroll cameras left"
                  className="glass-chip flex h-7 w-7 cursor-pointer items-center justify-center rounded-lg"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => scrollTrack(camTrackRef, 1)}
                  aria-label="Scroll cameras right"
                  className="glass-chip flex h-7 w-7 cursor-pointer items-center justify-center rounded-lg"
                >
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>

            <div
              ref={camTrackRef}
              className="no-scrollbar flex snap-x snap-mandatory gap-3 overflow-x-auto pb-2"
            >
              {CINEMA_CAMERAS.map((cam) => {
                const isSelected = cam.id === config.cameraId;
                return (
                  <button
                    key={cam.id}
                    type="button"
                    onClick={() =>
                      onChange({
                        ...config,
                        enabled: true,
                        cameraId: cam.id,
                      })
                    }
                    className={`w-[235px] shrink-0 cursor-pointer snap-start rounded-2xl border p-3 text-left transition ${
                      isSelected
                        ? "border-accent-blue/65 bg-gradient-to-br from-white via-glass-sky/55 to-glass-lavender/45 shadow-md"
                        : "border-white/90 bg-white/75 hover:border-indigo-200 hover:bg-white/95"
                    }`}
                  >
                    <GearPhoto
                      src={cam.photoUrl}
                      alt={`${cam.brand} ${cam.model}`}
                      darkBackdrop={cam.darkPhotoBackdrop}
                      placeholderLabel="Prompt-Emulated Framing Preset"
                    />
                    <div className="mt-2.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                      {cam.brand}
                    </div>
                    <div className="font-display text-sm font-semibold text-ink-primary">
                      {cam.model}
                    </div>
                    <p className="mt-1 line-clamp-2 text-[11px] leading-snug text-ink-secondary">
                      {cam.sensorSummary}
                    </p>
                    <p className="mt-1.5 truncate text-[10px] text-ink-muted">
                      {cam.sourceAttribution}
                    </p>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Quick FOV Focal Length Tiles */}
          <div>
            <h4 className="mb-2 font-display text-xs font-semibold uppercase tracking-[0.06em] text-ink-primary">
              Quick Focal Length & FOV
            </h4>
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-6">
              {CINEMA_LENS_PRESETS.map((preset) => {
                const active = config.focalMm === preset.mm;
                return (
                  <button
                    key={preset.mm}
                    type="button"
                    onClick={() => onChange({ ...config, enabled: true, focalMm: preset.mm })}
                    className={`flex cursor-pointer flex-col items-start gap-1 rounded-xl border p-2.5 text-left transition ${
                      active ? "glass-chip-active" : "glass-chip"
                    }`}
                  >
                    <div className="flex w-full items-center justify-between gap-1">
                      <span className="font-display text-sm font-semibold">{preset.label}</span>
                      <span className="font-mono text-[10px] text-ink-muted">
                        {preset.fovDegrees}°
                      </span>
                    </div>
                    <FovConeSvg fovDegrees={preset.fovDegrees} active={active} />
                  </button>
                );
              })}
            </div>
            <p className="mt-1.5 text-[11px] text-ink-secondary">{closestPreset.description}</p>
          </div>

          {/* Aperture, Focus, Framing Chips */}
          <div className="grid gap-4 md:grid-cols-3">
            <div>
              <div className="mb-2 flex items-center gap-1.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                <Aperture className="h-3 w-3" /> Aperture Look
              </div>
              <div className="flex flex-wrap gap-1.5">
                {MOTION_AND_OPTICS_PRESETS.apertureLooks.map((opt) => (
                  <GlassChipPill
                    key={opt}
                    active={config.apertureLook === opt}
                    onClick={() => onChange({ ...config, enabled: true, apertureLook: opt })}
                  >
                    {opt.split(" ")[0]}
                  </GlassChipPill>
                ))}
              </div>
            </div>

            <div>
              <div className="mb-2 flex items-center gap-1.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                <Focus className="h-3 w-3" /> Focus Behavior
              </div>
              <div className="flex flex-wrap gap-1.5">
                {MOTION_AND_OPTICS_PRESETS.focusBehaviors.map((opt) => (
                  <GlassChipPill
                    key={opt}
                    active={config.focusBehavior === opt}
                    onClick={() => onChange({ ...config, enabled: true, focusBehavior: opt })}
                  >
                    {opt.replace("Smooth ", "").replace("Continuous ", "")}
                  </GlassChipPill>
                ))}
              </div>
            </div>

            <div>
              <div className="mb-2 flex items-center gap-1.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                <Frame className="h-3 w-3" /> Framing & Composition
              </div>
              <div className="flex flex-wrap gap-1.5">
                {MOTION_AND_OPTICS_PRESETS.framingPresets.map((opt) => (
                  <GlassChipPill
                    key={opt}
                    active={config.framingPreset === opt}
                    onClick={() => onChange({ ...config, enabled: true, framingPreset: opt })}
                  >
                    {opt}
                  </GlassChipPill>
                ))}
              </div>
            </div>
          </div>
        </div>
      )}
    </GlassCard>
  );
}
