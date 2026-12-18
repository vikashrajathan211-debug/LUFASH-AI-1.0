import crypto from "node:crypto";
import net from "node:net";
import tls from "node:tls";
import {
  EmailOtpNotConfiguredError,
  InvalidEmailError,
  OtpAttemptsExceededError,
  OtpCooldownError,
  OtpExpiredError,
  OtpIncorrectError,
  ValidationError,
} from "../errors/ErrorHandlingSystem.mjs";

const EMAIL_REGEX = /^[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+$/;
const FIREBASE_CUSTOM_TOKEN_AUDIENCE =
  "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit";

export class EmailOtpAuthManager {
  constructor({
    otpTtlMs = Number(process.env.EMAIL_OTP_TTL_SECONDS || 300) * 1000,
    resendCooldownMs = Number(process.env.EMAIL_OTP_COOLDOWN_SECONDS || 60) * 1000,
    maxVerifyAttempts = Number(process.env.EMAIL_OTP_MAX_ATTEMPTS || 5),
    emailFrom = process.env.EMAIL_FROM || "",
    resendApiKey = process.env.RESEND_API_KEY || "",
    smtpHost = process.env.SMTP_HOST || "",
    smtpPort = Number(process.env.SMTP_PORT || 465),
    smtpSecure = (process.env.SMTP_SECURE || "true").toLowerCase() !== "false",
    smtpUser = process.env.SMTP_USER || "",
    smtpPass = process.env.SMTP_PASS || "",
    serviceAccountClientEmail = process.env.FIREBASE_SERVICE_ACCOUNT_CLIENT_EMAIL || "",
    serviceAccountPrivateKey = (process.env.FIREBASE_SERVICE_ACCOUNT_PRIVATE_KEY || "").replace(/\\n/g, "\n"),
    fetchImpl = globalThis.fetch,
    sendEmailImpl = null,
    mintCustomTokenImpl = null,
    nowFn = () => Date.now(),
  } = {}) {
    this.otpTtlMs = otpTtlMs;
    this.resendCooldownMs = resendCooldownMs;
    this.maxVerifyAttempts = maxVerifyAttempts;
    this.emailFrom = emailFrom.trim();
    this.resendApiKey = resendApiKey.trim();
    this.smtpHost = smtpHost.trim();
    this.smtpPort = smtpPort;
    this.smtpSecure = smtpSecure;
    this.smtpUser = smtpUser.trim();
    this.smtpPass = smtpPass;
    this.serviceAccountClientEmail = serviceAccountClientEmail.trim();
    this.serviceAccountPrivateKey = serviceAccountPrivateKey.trim();
    this.fetchImpl = fetchImpl;
    this.sendEmailImpl = sendEmailImpl;
    this.mintCustomTokenImpl = mintCustomTokenImpl;
    this.nowFn = nowFn;
    this.challenges = new Map();
  }

  hasEmailProvider() {
    if (this.sendEmailImpl) return true;
    const hasResend = Boolean(this.resendApiKey && this.emailFrom);
    const hasSmtp = Boolean(this.smtpHost && this.smtpUser && this.smtpPass && this.emailFrom);
    return hasResend || hasSmtp;
  }

  hasFirebaseTokenSigner() {
    if (this.mintCustomTokenImpl) return true;
    return Boolean(this.serviceAccountClientEmail && this.serviceAccountPrivateKey);
  }

  isConfigured() {
    return this.hasEmailProvider() && this.hasFirebaseTokenSigner();
  }

  normalizeAndValidateEmail(rawEmail) {
    if (typeof rawEmail !== "string") {
      throw new InvalidEmailError();
    }
    if (/[\r\n\0]/.test(rawEmail)) {
      throw new InvalidEmailError();
    }
    const normalized = rawEmail.trim().toLowerCase();
    if (!normalized || normalized.length > 254 || !EMAIL_REGEX.test(normalized)) {
      throw new InvalidEmailError();
    }
    return normalized;
  }

  maskEmail(email) {
    const [local, domain] = email.split("@");
    if (!local || !domain) return email;
    const visible = local.length <= 2 ? local[0] : local.slice(0, 2);
    return `${visible}${"*".repeat(Math.max(2, Math.min(5, local.length - 1)))}@${domain}`;
  }

  async sendOtp({ rawEmail }) {
    const email = this.normalizeAndValidateEmail(rawEmail);

    if (!this.isConfigured()) {
      throw new EmailOtpNotConfiguredError();
    }

    const now = this.nowFn();
    const existing = this.challenges.get(email);
    if (existing && existing.cooldownUntil > now) {
      const retryAfterSeconds = Math.max(1, Math.ceil((existing.cooldownUntil - now) / 1000));
      throw new OtpCooldownError(retryAfterSeconds);
    }

    const code = crypto.randomInt(0, 1_000_000).toString().padStart(6, "0");
    const salt = crypto.randomBytes(16).toString("hex");
    const codeHash = hashOtp(code, salt);

    await this.dispatchEmail({
      to: email,
      code,
      expiresMinutes: Math.max(1, Math.round(this.otpTtlMs / 60_000)),
    });

    this.challenges.set(email, {
      salt,
      codeHash,
      expiresAt: now + this.otpTtlMs,
      cooldownUntil: now + this.resendCooldownMs,
      attempts: 0,
    });

    return {
      ok: true,
      maskedEmail: this.maskEmail(email),
      expiresInSeconds: Math.round(this.otpTtlMs / 1000),
      resendAfterSeconds: Math.round(this.resendCooldownMs / 1000),
    };
  }

  async verifyOtp({ rawEmail, rawCode }) {
    const email = this.normalizeAndValidateEmail(rawEmail);
    const code = typeof rawCode === "string" ? rawCode.trim() : "";

    if (!/^\d{6}$/.test(code)) {
      throw new ValidationError("Enter the 6-digit OTP sent to your email address.");
    }

    if (!this.hasFirebaseTokenSigner()) {
      throw new EmailOtpNotConfiguredError();
    }

    const record = this.challenges.get(email);
    const now = this.nowFn();
    if (!record || now > record.expiresAt) {
      this.challenges.delete(email);
      throw new OtpExpiredError();
    }

    if (record.attempts >= this.maxVerifyAttempts) {
      this.challenges.delete(email);
      throw new OtpAttemptsExceededError();
    }

    const candidateHash = hashOtp(code, record.salt);
    const matches =
      candidateHash.length === record.codeHash.length &&
      crypto.timingSafeEqual(candidateHash, record.codeHash);

    if (!matches) {
      record.attempts += 1;
      if (record.attempts >= this.maxVerifyAttempts) {
        this.challenges.delete(email);
        throw new OtpAttemptsExceededError();
      }
      const attemptsRemaining = Math.max(0, this.maxVerifyAttempts - record.attempts);
      throw new OtpIncorrectError(attemptsRemaining);
    }

    this.challenges.delete(email);

    const uid = deriveEmailUid(email);
    const customToken = await this.mintFirebaseCustomToken({
      uid,
      email,
    });

    return {
      ok: true,
      uid,
      email,
      customToken,
    };
  }

  async dispatchEmail({ to, code, expiresMinutes }) {
    if (this.sendEmailImpl) {
      await this.sendEmailImpl({ to, code, expiresMinutes });
      return;
    }

    const subject = "Your Lufash AI login code";
    const text = [
      `Your Lufash AI 6-digit verification code is: ${code}`,
      "",
      `This code expires in ${expiresMinutes} minutes.`,
      "If you did not request this login code, you can safely ignore this email.",
    ].join("\n");
    const html = `
      <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif; background:#09090D; color:#F5F5F7; padding:28px; border-radius:16px;">
        <h2 style="margin:0 0 12px; color:#FACC15;">Lufash AI</h2>
        <p style="margin:0 0 16px; color:#D1D5DB;">Enter this 6-digit verification code inside Lufash AI to sign in:</p>
        <div style="font-size:32px; font-weight:700; letter-spacing:8px; background:#14141C; border:1px solid #2A2A35; border-radius:12px; padding:16px 20px; display:inline-block; color:#FFFFFF;">
          ${code}
        </div>
        <p style="margin:16px 0 0; font-size:13px; color:#9CA3AF;">Expires in ${expiresMinutes} minutes. Do not share this code with anyone.</p>
      </div>
    `.trim();

    if (this.resendApiKey && this.emailFrom) {
      const response = await this.fetchImpl("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${this.resendApiKey}`,
        },
        body: JSON.stringify({
          from: this.emailFrom,
          to: [to],
          subject,
          text,
          html,
        }),
        signal: AbortSignal.timeout(15_000),
      });

      if (!response.ok) {
        throw new Error(`Email delivery failed with HTTP ${response.status}`);
      }
      return;
    }

    await sendSmtpEmail({
      host: this.smtpHost,
      port: this.smtpPort,
      secure: this.smtpSecure,
      user: this.smtpUser,
      pass: this.smtpPass,
      from: this.emailFrom,
      to,
      subject,
      text,
    });
  }

  async mintFirebaseCustomToken({ uid, email }) {
    if (this.mintCustomTokenImpl) {
      return this.mintCustomTokenImpl({ uid, email });
    }

    const nowSec = Math.floor(this.nowFn() / 1000);
    const header = base64UrlJson({ alg: "RS256", typ: "JWT" });
    const payload = base64UrlJson({
      iss: this.serviceAccountClientEmail,
      sub: this.serviceAccountClientEmail,
      aud: FIREBASE_CUSTOM_TOKEN_AUDIENCE,
      iat: nowSec,
      exp: nowSec + 3600,
      uid,
      claims: {
        email,
        email_verified: true,
        auth_provider: "email_otp",
      },
    });
    const signingInput = `${header}.${payload}`;
    const signature = crypto.sign("RSA-SHA256", Buffer.from(signingInput, "utf8"), this.serviceAccountPrivateKey);
    return `${signingInput}.${base64UrlBuffer(signature)}`;
  }
}

export function deriveEmailUid(normalizedEmail) {
  const digest = crypto.createHash("sha256").update(normalizedEmail, "utf8").digest("hex");
  return `email_${digest.slice(0, 28)}`;
}

function hashOtp(code, saltHex) {
  return crypto.scryptSync(code, saltHex, 32);
}

function base64UrlJson(obj) {
  return base64UrlBuffer(Buffer.from(JSON.stringify(obj), "utf8"));
}

function base64UrlBuffer(buf) {
  return buf.toString("base64").replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function extractAddress(fromHeader) {
  const match = fromHeader.match(/<([^>]+)>/);
  return (match ? match[1] : fromHeader).trim();
}

async function sendSmtpEmail({ host, port, secure, user, pass, from, to, subject, text }) {
  const fromAddress = extractAddress(from);
  const envelopeFrom = fromAddress.replace(/[\r\n<>]/g, "");
  const envelopeTo = to.replace(/[\r\n<>]/g, "");

  return new Promise((resolve, reject) => {
    let settled = false;
    const fail = (err) => {
      if (!settled) {
        settled = true;
        socket.destroy();
        reject(err);
      }
    };

    const socket = secure
      ? tls.connect({ host, port, servername: host, rejectUnauthorized: true })
      : net.connect({ host, port });

    socket.setTimeout(15_000, () => fail(new Error("SMTP connection timed out.")));
    socket.on("error", fail);

    let buffer = "";
    let pendingLineResolve = null;

    const readResponse = () =>
      new Promise((resLine, rejLine) => {
        const tryParse = () => {
          const lines = buffer.split(/\r?\n/);
          for (let i = 0; i < lines.length - 1; i += 1) {
            const line = lines[i];
            if (/^\d{3} /.test(line)) {
              const collected = lines.slice(0, i + 1).join("\n");
              buffer = lines.slice(i + 1).join("\n");
              const code = Number(line.slice(0, 3));
              resLine({ code, text: collected });
              return true;
            }
          }
          return false;
        };

        if (tryParse()) return;
        pendingLineResolve = () => {
          if (tryParse()) {
            pendingLineResolve = null;
          }
        };
        socket.once("close", () => rejLine(new Error("SMTP connection closed unexpectedly.")));
      });

    socket.on("data", (chunk) => {
      buffer += chunk.toString("utf8");
      if (pendingLineResolve) pendingLineResolve();
    });

    const sendCommand = async (cmd, expectedCodes) => {
      socket.write(`${cmd}\r\n`);
      const resp = await readResponse();
      if (!expectedCodes.includes(resp.code)) {
        throw new Error(`SMTP error (${resp.code}) for command.`);
      }
      return resp;
    };

    (async () => {
      const greeting = await readResponse();
      if (greeting.code !== 220) {
        throw new Error(`SMTP server rejected connection (${greeting.code}).`);
      }

      await sendCommand("EHLO lufash.ai", [250]);
      await sendCommand("AUTH LOGIN", [334]);
      await sendCommand(Buffer.from(user, "utf8").toString("base64"), [334]);
      await sendCommand(Buffer.from(pass, "utf8").toString("base64"), [235]);
      await sendCommand(`MAIL FROM:<${envelopeFrom}>`, [250]);
      await sendCommand(`RCPT TO:<${envelopeTo}>`, [250, 251]);
      await sendCommand("DATA", [354]);

      const escapedBody = text.replace(/\r?\n/g, "\r\n").replace(/^\./gm, "..");
      const message = [
        `From: ${from}`,
        `To: <${envelopeTo}>`,
        `Subject: ${subject}`,
        "MIME-Version: 1.0",
        "Content-Type: text/plain; charset=UTF-8",
        "",
        escapedBody,
        ".",
      ].join("\r\n");

      await sendCommand(message, [250]);
      await sendCommand("QUIT", [221]).catch(() => {});
      if (!settled) {
        settled = true;
        socket.end();
        resolve();
      }
    })().catch(fail);
  });
}
