import { useState } from "react";
import {
  ArrowLeft,
  Eye,
  EyeOff,
  Mail,
  Phone,
  Shield,
  UserCheck,
} from "lucide-react";
import { adminLogin } from "../lib/api";
import {
  GlassCard,
  GlassGradientButton,
  GlassLogoHalo,
  StatusBadge,
} from "../components/GlassUI";

interface LoginScreenProps {
  onBack: () => void;
  onContinueAsGuest: () => void;
  onOpenEmailOtp: () => void;
  onOpenPhoneOtp: () => void;
  onAdminAuthenticated: (params: {
    uid: string;
    adminName: string;
    mobileNumber: string;
    token?: string;
  }) => void;
}

export function LoginScreen({
  onBack,
  onContinueAsGuest,
  onOpenEmailOtp,
  onOpenPhoneOtp,
  onAdminAuthenticated,
}: LoginScreenProps) {
  const [adminName, setAdminName] = useState("");
  const [mobileNumber, setMobileNumber] = useState("");
  const [adminCode, setAdminCode] = useState("");
  const [showCode, setShowCode] = useState(false);
  const [adminLoading, setAdminLoading] = useState(false);
  const [adminError, setAdminError] = useState<string | null>(null);
  const [googleNotice, setGoogleNotice] = useState<string | null>(null);

  const handleAdminSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!adminName.trim() || !mobileNumber.trim() || !adminCode.trim()) {
      setAdminError("Enter Admin Name, Registered Mobile Number, and Admin Login Code.");
      return;
    }
    setAdminLoading(true);
    setAdminError(null);
    const res = await adminLogin({
      adminName: adminName.trim(),
      mobileNumber: mobileNumber.trim(),
      adminCode: adminCode.trim(),
    });
    setAdminLoading(false);
    if (!res.ok) {
      setAdminError(res.message);
      return;
    }
    onAdminAuthenticated({
      uid: res.uid,
      adminName: res.adminName,
      mobileNumber: res.mobileNumber,
      token: res.token,
    });
  };

  return (
    <div className="min-h-screen pb-14">
      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-4xl items-center gap-3 px-4 py-3 sm:px-6">
          <button
            type="button"
            onClick={onBack}
            aria-label="Back to studio"
            className="glass-chip flex h-9 w-9 cursor-pointer items-center justify-center rounded-xl text-ink-primary"
          >
            <ArrowLeft className="h-4 w-4" />
          </button>
          <div>
            <h1 className="font-display text-base font-bold text-ink-primary">Sign In to Lufash AI</h1>
            <p className="font-mono text-[10px] text-ink-muted">Optional — Guest Mode is always available</p>
          </div>
        </div>
      </header>

      <main className="mx-auto grid max-w-4xl gap-5 px-4 pt-6 sm:px-6 lg:grid-cols-2">
        {/* Standard Sign-In Card */}
        <GlassCard className="flex flex-col items-center text-center">
          <GlassLogoHalo size="xl" spin className="animate-glass-float" />
          <h2 className="mt-4 font-display text-2xl font-bold tracking-tight text-ink-primary">
            Lufash AI
          </h2>
          <p className="mt-1 max-w-xs text-xs leading-relaxed text-ink-secondary">
            Direct cinematic scenes with real camera optics and self-hosted GPU video engines.
          </p>

          <div className="mt-6 w-full space-y-2.5">
            <GlassGradientButton
              fullWidth
              variant="subtle"
              onClick={() =>
                setGoogleNotice(
                  "Google Sign-In requires Firebase Web Auth credentials (VITE_FIREBASE_*) to be configured in this deployment. Use Email OTP, Admin Login, or Guest Mode meanwhile."
                )
              }
            >
              <svg className="h-4 w-4" viewBox="0 0 24 24" aria-hidden="true">
                <path
                  fill="#4285F4"
                  d="M23.49 12.27c0-.79-.07-1.54-.19-2.27H12v4.51h6.47c-.29 1.48-1.14 2.73-2.4 3.58v3h3.86c2.26-2.09 3.56-5.17 3.56-8.82z"
                />
                <path
                  fill="#34A853"
                  d="M12 24c3.24 0 5.95-1.08 7.93-2.91l-3.86-3c-1.08.72-2.45 1.16-4.07 1.16-3.13 0-5.78-2.11-6.73-4.96H1.29v3.09C3.26 21.3 7.31 24 12 24z"
                />
                <path
                  fill="#FBBC05"
                  d="M5.27 14.29c-.25-.72-.38-1.49-.38-2.29s.14-1.57.38-2.29V6.62H1.29C.47 8.24 0 10.06 0 12s.47 3.76 1.29 5.38l3.98-3.09z"
                />
                <path
                  fill="#EA4335"
                  d="M12 4.75c1.77 0 3.35.61 4.6 1.8l3.42-3.42C17.95 1.19 15.24 0 12 0 7.31 0 3.26 2.7 1.29 6.62l3.98 3.09c.95-2.85 3.6-4.96 6.73-4.96z"
                />
              </svg>
              Continue with Google
            </GlassGradientButton>

            {googleNotice && (
              <p className="rounded-xl bg-status-warning-bg px-3 py-2 text-left text-[11px] leading-relaxed text-status-warning">
                {googleNotice}
              </p>
            )}

            <GlassGradientButton fullWidth variant="subtle" onClick={onOpenPhoneOtp}>
              <Phone className="h-4 w-4 text-accent-blue" /> Continue with Mobile Number
            </GlassGradientButton>

            <GlassGradientButton fullWidth variant="subtle" onClick={onOpenEmailOtp}>
              <Mail className="h-4 w-4 text-accent-violet" /> Continue with Email
            </GlassGradientButton>

            <div className="py-1 font-mono text-[10px] uppercase tracking-widest text-ink-muted">
              or
            </div>

            <GlassGradientButton fullWidth onClick={onContinueAsGuest}>
              <UserCheck className="h-4 w-4" /> Continue as Guest
            </GlassGradientButton>
          </div>
        </GlassCard>

        {/* Visually Distinct Admin Login Card */}
        <GlassCard variant="admin">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5">
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-indigo-100 text-accent-indigo-admin">
                <Shield className="h-5 w-5" />
              </div>
              <div>
                <h2 className="font-display text-base font-bold text-accent-indigo-deep">
                  Admin Login
                </h2>
                <p className="text-[11px] text-ink-secondary">
                  Server-verified owner session
                </p>
              </div>
            </div>
            <StatusBadge tone="admin">PROTECTED</StatusBadge>
          </div>

          <form onSubmit={handleAdminSubmit} className="mt-5 space-y-3.5">
            <div>
              <label
                htmlFor="admin-name-input"
                className="mb-1 block font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-secondary"
              >
                Admin Name
              </label>
              <input
                id="admin-name-input"
                type="text"
                autoComplete="name"
                value={adminName}
                onChange={(e) => setAdminName(e.target.value)}
                placeholder="Authorized admin name"
                className="glass-input w-full rounded-xl px-3.5 py-2.5 text-sm"
              />
            </div>

            <div>
              <label
                htmlFor="admin-phone-input"
                className="mb-1 block font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-secondary"
              >
                Registered Mobile Number
              </label>
              <input
                id="admin-phone-input"
                type="tel"
                autoComplete="tel"
                value={mobileNumber}
                onChange={(e) => setMobileNumber(e.target.value)}
                placeholder="+91 9876543210"
                className="glass-input w-full rounded-xl px-3.5 py-2.5 text-sm"
              />
            </div>

            <div>
              <label
                htmlFor="admin-code-input"
                className="mb-1 block font-mono text-[10px] font-semibold uppercase tracking-wider text-ink-secondary"
              >
                Admin Login Code
              </label>
              <div className="relative">
                <input
                  id="admin-code-input"
                  type={showCode ? "text" : "password"}
                  autoComplete="current-password"
                  value={adminCode}
                  onChange={(e) => setAdminCode(e.target.value)}
                  placeholder="Enter server-configured PIN / code"
                  className="glass-input w-full rounded-xl px-3.5 py-2.5 pr-10 text-sm"
                />
                <button
                  type="button"
                  onClick={() => setShowCode((s) => !s)}
                  aria-label={showCode ? "Hide login code" : "Show login code"}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 cursor-pointer rounded-lg p-1 text-ink-muted hover:text-ink-primary"
                >
                  {showCode ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            {adminError && (
              <p className="rounded-xl bg-status-error-bg px-3 py-2 text-xs text-status-error">
                {adminError}
              </p>
            )}

            <GlassGradientButton
              type="submit"
              fullWidth
              variant="admin"
              disabled={adminLoading}
            >
              {adminLoading ? "Verifying with server…" : "Sign In as Admin"}
            </GlassGradientButton>

            <p className="text-[11px] leading-relaxed text-ink-muted">
              Verified directly by <span className="font-mono">/api/v1/auth/admin/login</span>{" "}
              against <span className="font-mono">ADMIN_NAME</span>,{" "}
              <span className="font-mono">OWNER_PHONE</span>, and{" "}
              <span className="font-mono">ADMIN_PIN</span> environment variables.
            </p>
          </form>
        </GlassCard>
      </main>
    </div>
  );
}
