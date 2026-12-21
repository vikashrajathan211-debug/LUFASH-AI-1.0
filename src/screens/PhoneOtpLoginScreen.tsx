import { useEffect, useState } from "react";
import { ArrowLeft, Phone, ShieldAlert } from "lucide-react";
import { SUPPORTED_COUNTRY_CODES } from "../data/videoModels";
import { GlassCard, GlassGradientButton, GlassLogoHalo } from "../components/GlassUI";

interface PhoneOtpLoginScreenProps {
  mode: "sign_in" | "link_phone";
  onBack: () => void;
}

export function PhoneOtpLoginScreen({ mode, onBack }: PhoneOtpLoginScreenProps) {
  const [selectedIso, setSelectedIso] = useState(SUPPORTED_COUNTRY_CODES[0].isoCode);
  const [localDigits, setLocalDigits] = useState("");
  const [step, setStep] = useState<"phone" | "otp">("phone");
  const [cooldown, setCooldown] = useState(0);
  const [notice, setNotice] = useState<string | null>(null);

  const country =
    SUPPORTED_COUNTRY_CODES.find((c) => c.isoCode === selectedIso) ?? SUPPORTED_COUNTRY_CODES[0];

  useEffect(() => {
    if (cooldown <= 0) return;
    const t = window.setInterval(() => setCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => window.clearInterval(t);
  }, [cooldown]);

  const cleanedDigits = localDigits.replace(/\D/g, "");
  const isValid =
    cleanedDigits.length >= country.minDigits && cleanedDigits.length <= country.maxDigits;

  const maskedE164 =
    cleanedDigits.length >= 4
      ? `${country.dialCode} ••••••${cleanedDigits.slice(-4)}`
      : `${country.dialCode} ${cleanedDigits}`;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!isValid) {
      setNotice(
        `Enter ${country.minDigits === country.maxDigits ? country.minDigits : `${country.minDigits}–${country.maxDigits}`} digits for ${country.name}.`
      );
      return;
    }
    setNotice(
      "Phone SMS OTP verification requires Firebase Web Phone Auth (VITE_FIREBASE_* + reCAPTCHA verifier) to be configured in this deployment. No SMS was sent and no session was faked."
    );
    setCooldown(60);
    setStep("otp");
  };

  return (
    <div className="min-h-screen pb-14">
      <header className="glass-topbar sticky top-0 z-20">
        <div className="mx-auto flex max-w-lg items-center gap-3 px-4 py-3">
          <button
            type="button"
            onClick={() => (step === "otp" ? setStep("phone") : onBack())}
            aria-label="Back"
            className="glass-chip flex h-9 w-9 cursor-pointer items-center justify-center rounded-xl text-ink-primary"
          >
            <ArrowLeft className="h-4 w-4" />
          </button>
          <h1 className="font-display text-base font-bold text-ink-primary">
            {mode === "link_phone" ? "Link Mobile Number" : "Mobile Number Sign-In"}
          </h1>
        </div>
      </header>

      <main className="mx-auto max-w-lg px-4 pt-8">
        <GlassCard className="p-6">
          <div className="flex flex-col items-center text-center">
            <GlassLogoHalo size="lg" />
            <h2 className="mt-4 font-display text-xl font-semibold text-ink-primary">
              {step === "phone"
                ? mode === "link_phone"
                  ? "Link Your Mobile Number"
                  : "Continue with Mobile Number"
                : "Firebase Web Phone Auth Required"}
            </h2>
            <p className="mt-1 text-xs leading-relaxed text-ink-secondary">
              {step === "phone"
                ? "Select your country code and enter your mobile number in E.164 format."
                : `Target number: ${maskedE164}`}
            </p>
          </div>

          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div className="grid grid-cols-3 gap-2.5">
              <div>
                <label
                  htmlFor="country-select"
                  className="mb-1 block font-mono text-[10px] font-semibold uppercase text-ink-muted"
                >
                  Country
                </label>
                <select
                  id="country-select"
                  value={selectedIso}
                  onChange={(e) => setSelectedIso(e.target.value)}
                  className="glass-input w-full rounded-xl px-2.5 py-2.5 text-xs font-semibold"
                >
                  {SUPPORTED_COUNTRY_CODES.map((c) => (
                    <option key={c.isoCode} value={c.isoCode}>
                      {c.isoCode} {c.dialCode}
                    </option>
                  ))}
                </select>
              </div>
              <div className="col-span-2">
                <label
                  htmlFor="phone-digits-input"
                  className="mb-1 block font-mono text-[10px] font-semibold uppercase text-ink-muted"
                >
                  Mobile Number
                </label>
                <div className="relative">
                  <Phone className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
                  <input
                    id="phone-digits-input"
                    type="tel"
                    inputMode="numeric"
                    value={localDigits}
                    onChange={(e) => {
                      setLocalDigits(e.target.value.replace(/[^\d\s-]/g, ""));
                      setNotice(null);
                    }}
                    placeholder="9876543210"
                    className="glass-input w-full rounded-xl py-2.5 pl-9 pr-3 text-sm tabular-nums"
                  />
                </div>
              </div>
            </div>

            {notice && (
              <div className="flex items-start gap-2 rounded-xl bg-status-warning-bg p-3 text-xs leading-relaxed text-status-warning">
                <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0" />
                <p>{notice}</p>
              </div>
            )}

            <GlassGradientButton type="submit" fullWidth disabled={cooldown > 0 && step === "otp"}>
              {step === "otp" && cooldown > 0
                ? `Retry check in ${cooldown}s`
                : mode === "link_phone"
                ? "Verify & Link Number"
                : "Send SMS Code"}
            </GlassGradientButton>
          </form>
        </GlassCard>
      </main>
    </div>
  );
}
