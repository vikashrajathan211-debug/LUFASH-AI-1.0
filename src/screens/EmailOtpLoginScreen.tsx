import { useEffect, useState } from "react";
import { ArrowLeft, Mail, ShieldCheck } from "lucide-react";
import { sendEmailOtp, verifyEmailOtp } from "../lib/api";
import { GlassCard, GlassGradientButton, GlassLogoHalo } from "../components/GlassUI";

interface EmailOtpLoginScreenProps {
  onBack: () => void;
  onAuthenticated: (params: { uid: string; email: string; token?: string }) => void;
}

export function EmailOtpLoginScreen({ onBack, onAuthenticated }: EmailOtpLoginScreenProps) {
  const [step, setStep] = useState<"email" | "code">("email");
  const [email, setEmail] = useState("");
  const [maskedEmail, setMaskedEmail] = useState("");
  const [code, setCode] = useState("");
  const [cooldown, setCooldown] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (cooldown <= 0) return;
    const t = window.setInterval(() => setCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => window.clearInterval(t);
  }, [cooldown]);

  const handleSend = async (e?: React.FormEvent) => {
    e?.preventDefault();
    const cleaned = email.trim().toLowerCase();
    if (!cleaned.includes("@") || !cleaned.includes(".")) {
      setError("Enter a valid email address.");
      return;
    }
    setLoading(true);
    setError(null);
    const res = await sendEmailOtp(cleaned);
    setLoading(false);
    if (!res.ok) {
      setError(res.message);
      return;
    }
    setMaskedEmail(res.maskedEmail || cleaned);
    setStep("code");
    setCooldown(60);
  };

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanedCode = code.replace(/\D/g, "");
    if (cleanedCode.length < 4) {
      setError("Enter the verification code sent to your email.");
      return;
    }
    setLoading(true);
    setError(null);
    const res = await verifyEmailOtp(email.trim().toLowerCase(), cleanedCode);
    setLoading(false);
    if (!res.ok) {
      setError(res.message);
      return;
    }
    onAuthenticated({ uid: res.uid, email: res.email, token: res.token });
  };

  return (
    <div className="min-h-screen pb-14">
      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-lg items-center gap-3 px-4 py-3">
          <button
            type="button"
            onClick={() => (step === "code" ? setStep("email") : onBack())}
            aria-label="Back"
            className="glass-chip flex h-9 w-9 cursor-pointer items-center justify-center rounded-xl text-ink-primary"
          >
            <ArrowLeft className="h-4 w-4" />
          </button>
          <h1 className="font-display text-base font-bold text-ink-primary">Email Verification</h1>
        </div>
      </header>

      <main className="mx-auto max-w-lg px-4 pt-8">
        <GlassCard className="p-6">
          <div className="flex flex-col items-center text-center">
            <GlassLogoHalo size="lg" />
            <h2 className="mt-4 font-display text-xl font-semibold text-ink-primary">
              {step === "email" ? "Continue with Email" : "Enter Verification Code"}
            </h2>
            <p className="mt-1 text-xs leading-relaxed text-ink-secondary">
              {step === "email"
                ? "We will send a one-time passcode via the configured backend email provider (Resend or SMTP)."
                : `Enter the code sent to ${maskedEmail}.`}
            </p>
          </div>

          {step === "email" ? (
            <form onSubmit={handleSend} className="mt-6 space-y-4">
              <div>
                <label
                  htmlFor="otp-email-input"
                  className="mb-1 block font-mono text-[10px] font-semibold uppercase text-ink-muted"
                >
                  Email Address
                </label>
                <div className="relative">
                  <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
                  <input
                    id="otp-email-input"
                    type="email"
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="you@example.com"
                    className="glass-input w-full rounded-xl py-2.5 pl-9 pr-3 text-sm"
                  />
                </div>
              </div>
              {error && (
                <p className="rounded-xl bg-status-error-bg px-3 py-2 text-xs text-status-error">
                  {error}
                </p>
              )}
              <GlassGradientButton type="submit" fullWidth disabled={loading}>
                {loading ? "Sending code…" : "Send Verification Code"}
              </GlassGradientButton>
            </form>
          ) : (
            <form onSubmit={handleVerify} className="mt-6 space-y-4">
              <div>
                <label
                  htmlFor="otp-code-input"
                  className="mb-1 block font-mono text-[10px] font-semibold uppercase text-ink-muted"
                >
                  6-Digit Code
                </label>
                <div className="relative">
                  <ShieldCheck className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-accent-violet" />
                  <input
                    id="otp-code-input"
                    type="text"
                    inputMode="numeric"
                    maxLength={8}
                    value={code}
                    onChange={(e) => setCode(e.target.value)}
                    placeholder="123456"
                    className="glass-input w-full rounded-xl py-2.5 pl-9 pr-3 font-mono text-base tracking-[0.25em]"
                  />
                </div>
              </div>
              {error && (
                <p className="rounded-xl bg-status-error-bg px-3 py-2 text-xs text-status-error">
                  {error}
                </p>
              )}
              <GlassGradientButton type="submit" fullWidth disabled={loading}>
                {loading ? "Verifying…" : "Verify & Sign In"}
              </GlassGradientButton>
              <button
                type="button"
                disabled={cooldown > 0 || loading}
                onClick={() => void handleSend()}
                className="w-full cursor-pointer text-center text-xs font-semibold text-accent-violet disabled:cursor-not-allowed disabled:text-ink-muted"
              >
                {cooldown > 0 ? `Resend code in ${cooldown}s` : "Resend verification code"}
              </button>
            </form>
          )}
        </GlassCard>
      </main>
    </div>
  );
}
