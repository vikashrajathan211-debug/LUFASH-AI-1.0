import React, { useEffect } from "react";
import { X } from "lucide-react";

interface GlassCardProps extends React.HTMLAttributes<HTMLDivElement> {
  variant?: "default" | "active" | "admin";
  padding?: "none" | "sm" | "md" | "lg";
}

export function GlassCard({
  variant = "default",
  padding = "md",
  className = "",
  children,
  ...rest
}: GlassCardProps) {
  const variantClass =
    variant === "active"
      ? "glass-card-active"
      : variant === "admin"
      ? "glass-card-admin"
      : "glass-card";
  const padClass =
    padding === "none"
      ? ""
      : padding === "sm"
      ? "p-3"
      : padding === "lg"
      ? "p-6"
      : "p-4 sm:p-5";
  return (
    <div className={`${variantClass} rounded-2xl ${padClass} ${className}`} {...rest}>
      {children}
    </div>
  );
}

interface GlassGradientButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: "primary" | "admin" | "success" | "subtle";
  size?: "sm" | "md" | "lg";
  fullWidth?: boolean;
}

export function GlassGradientButton({
  variant = "primary",
  size = "md",
  fullWidth = false,
  className = "",
  children,
  ...rest
}: GlassGradientButtonProps) {
  const variantClass =
    variant === "admin"
      ? "glass-btn-admin"
      : variant === "success"
      ? "glass-btn-success"
      : variant === "subtle"
      ? "glass-chip font-semibold text-ink-primary"
      : "glass-btn-primary";
  const sizeClass =
    size === "sm"
      ? "px-3.5 py-2 text-xs rounded-xl"
      : size === "lg"
      ? "px-6 py-3.5 text-sm sm:text-base rounded-2xl"
      : "px-4 py-2.5 text-sm rounded-xl";
  return (
    <button
      className={`inline-flex cursor-pointer items-center justify-center gap-2 font-display font-semibold tracking-[0.01em] disabled:cursor-not-allowed disabled:opacity-55 ${variantClass} ${sizeClass} ${
        fullWidth ? "w-full" : ""
      } ${className}`}
      {...rest}
    >
      {children}
    </button>
  );
}

interface GlassLogoHaloProps {
  size?: "sm" | "md" | "lg" | "xl";
  spin?: boolean;
  className?: string;
  alt?: string;
}

export function GlassLogoHalo({
  size = "sm",
  spin = false,
  className = "",
  alt = "Lufash AI Emblem",
}: GlassLogoHaloProps) {
  const dimClass =
    size === "xl"
      ? "h-24 w-24 p-2.5"
      : size === "lg"
      ? "h-16 w-16 p-2"
      : size === "md"
      ? "h-11 w-11 p-1.5"
      : "h-9 w-9 p-1";

  return (
    <div className={`relative inline-flex shrink-0 items-center justify-center ${dimClass} ${className}`}>
      {spin && (
        <span
          aria-hidden="true"
          className="animate-orb-spin pointer-events-none absolute -inset-1 rounded-full opacity-75"
          style={{
            background:
              "conic-gradient(from 0deg, rgba(47,124,246,0.75), rgba(124,58,237,0.75), rgba(217,108,184,0.75), rgba(6,182,212,0.55), rgba(47,124,246,0.75))",
            WebkitMask: "radial-gradient(farthest-side, transparent calc(100% - 2.5px), #000 calc(100% - 2px))",
            mask: "radial-gradient(farthest-side, transparent calc(100% - 2.5px), #000 calc(100% - 2px))",
          }}
        />
      )}
      <div className="glass-logo-halo relative flex h-full w-full items-center justify-center overflow-hidden rounded-full">
        <img
          src="/assets/ic_studio_emblem.png"
          alt={alt}
          className="h-full w-full object-contain"
          referrerPolicy="no-referrer"
        />
      </div>
    </div>
  );
}

interface GlassChipPillProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  active?: boolean;
  tone?: "violet" | "blue" | "indigo";
}

export function GlassChipPill({
  active = false,
  className = "",
  children,
  ...rest
}: GlassChipPillProps) {
  return (
    <button
      type="button"
      className={`inline-flex cursor-pointer items-center justify-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-semibold transition-all disabled:cursor-not-allowed disabled:opacity-45 ${
        active ? "glass-chip-active" : "glass-chip"
      } ${className}`}
      {...rest}
    >
      {children}
    </button>
  );
}

interface StatusBadgeProps {
  tone: "success" | "warning" | "error" | "info" | "neutral" | "admin";
  children: React.ReactNode;
  dot?: boolean;
  className?: string;
}

export function StatusBadge({ tone, children, dot = false, className = "" }: StatusBadgeProps) {
  const styles =
    tone === "success"
      ? "bg-status-success-bg text-status-success border-emerald-200/80"
      : tone === "warning"
      ? "bg-status-warning-bg text-status-warning border-amber-200/80"
      : tone === "error"
      ? "bg-status-error-bg text-status-error border-rose-200/80"
      : tone === "admin"
      ? "bg-indigo-50 text-accent-indigo-admin border-indigo-200"
      : tone === "info"
      ? "bg-accent-container/80 text-accent-violet border-violet-200/80"
      : "bg-white/75 text-ink-secondary border-slate-200";
  const dotColor =
    tone === "success"
      ? "bg-status-success"
      : tone === "warning"
      ? "bg-status-warning"
      : tone === "error"
      ? "bg-status-error"
      : tone === "admin"
      ? "bg-accent-indigo-admin"
      : tone === "info"
      ? "bg-accent-violet"
      : "bg-ink-muted";

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-[0.06em] ${styles} ${className}`}
    >
      {dot && <span className={`h-1.5 w-1.5 rounded-full ${dotColor}`} />}
      {children}
    </span>
  );
}

interface GlassModalProps {
  open: boolean;
  title: string;
  subtitle?: string;
  onClose: () => void;
  children: React.ReactNode;
  maxWidth?: string;
}

export function GlassModal({
  open,
  title,
  subtitle,
  onClose,
  children,
  maxWidth = "max-w-md",
}: GlassModalProps) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={title}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/25 p-4 backdrop-blur-sm"
      onClick={onClose}
    >
      <div
        className={`animate-glass-enter glass-card w-full ${maxWidth} rounded-3xl p-5 sm:p-6`}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-3">
          <div>
            <h3 className="font-display text-lg font-semibold text-ink-primary">{title}</h3>
            {subtitle && <p className="mt-0.5 text-xs text-ink-secondary">{subtitle}</p>}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close dialog"
            className="glass-chip flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-full text-ink-secondary"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="mt-4">{children}</div>
      </div>
    </div>
  );
}
