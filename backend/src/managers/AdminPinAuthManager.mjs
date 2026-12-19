import crypto from "node:crypto";
import {
  BackendError,
  RateLimitError,
  ValidationError,
} from "../errors/ErrorHandlingSystem.mjs";

const EMAIL_REGEX = /^[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+$/;
const E164_LIKE_REGEX = /^\+?[1-9]\d{6,14}$/;
const FIREBASE_CUSTOM_TOKEN_AUDIENCE =
  "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit";

export function normalizeMobileNumber(rawMobile) {
  const cleaned = String(rawMobile || "").replace(/[\s\-().]/g, "").trim();
  if (!cleaned) return "";
  return cleaned.startsWith("+") ? `+${cleaned.slice(1).replace(/\D/g, "")}` : cleaned.replace(/\D/g, "");
}

export class AdminPinAuthManager {
  constructor({
    adminPin = process.env.ADMIN_PIN || "",
    adminName = process.env.ADMIN_NAME || "",
    ownerPhone = process.env.OWNER_PHONE || "",
    ownerEmail = process.env.OWNER_EMAIL || "",
    serviceAccountClientEmail = process.env.FIREBASE_SERVICE_ACCOUNT_CLIENT_EMAIL || "",
    serviceAccountPrivateKey = (process.env.FIREBASE_SERVICE_ACCOUNT_PRIVATE_KEY || "").replace(/\\n/g, "\n"),
    mintCustomTokenImpl = null,
    maxPerIpPerHour = 10,
    maxGlobalPerHour = 30,
    maxFailedAttempts = 5,
    lockoutMs = 15 * 60 * 1000,
    sessionTtlMs = 60 * 60 * 1000,
    windowMs = 60 * 60 * 1000,
    nowFn = () => Date.now(),
  } = {}) {
    this.ownerEmail = String(ownerEmail || "").trim().toLowerCase();
    this.adminName = String(adminName || "").trim();
    this.normalizedOwnerPhone = normalizeMobileNumber(ownerPhone);
    this.serviceAccountClientEmail = String(serviceAccountClientEmail || "").trim();
    this.serviceAccountPrivateKey = String(serviceAccountPrivateKey || "").trim();
    this.mintCustomTokenImpl = mintCustomTokenImpl;
    this.maxPerIpPerHour = maxPerIpPerHour;
    this.maxGlobalPerHour = maxGlobalPerHour;
    this.maxFailedAttempts = maxFailedAttempts;
    this.lockoutMs = lockoutMs;
    this.sessionTtlMs = sessionTtlMs;
    this.windowMs = windowMs;
    this.nowFn = nowFn;

    this.attempts = new Map();
    this.failedStreaks = new Map(); // clientKey -> { count, lockedUntil }
    this.revokedSessions = new Map(); // sid -> expiresAtMs

    this.hmacKey = crypto.randomBytes(32);

    const cleanPin = typeof adminPin === "string" ? adminPin.trim() : "";
    this.pinDigest = cleanPin
      ? crypto.createHmac("sha256", this.hmacKey).update(`pin:${cleanPin}`, "utf8").digest()
      : null;

    const cleanAdminName = this.adminName.toLowerCase();
    this.nameDigest = cleanAdminName
      ? crypto.createHmac("sha256", this.hmacKey).update(`name:${cleanAdminName}`, "utf8").digest()
      : null;

    this.phoneDigest = this.normalizedOwnerPhone && E164_LIKE_REGEX.test(this.normalizedOwnerPhone)
      ? crypto.createHmac("sha256", this.hmacKey).update(`phone:${this.normalizedOwnerPhone}`, "utf8").digest()
      : null;

    const versionKey = this.serviceAccountPrivateKey || this.hmacKey;
    const versionMaterial = `pin-ver:${cleanPin}|${cleanAdminName}|${this.normalizedOwnerPhone}`;
    this.pinVersion = cleanPin
      ? crypto.createHmac("sha256", versionKey).update(versionMaterial, "utf8").digest("hex").slice(0, 16)
      : "";
  }

  hasPin() {
    return Boolean(this.pinDigest && EMAIL_REGEX.test(this.ownerEmail));
  }

  hasFirebaseTokenSigner() {
    if (this.mintCustomTokenImpl) return true;
    return Boolean(this.serviceAccountClientEmail && this.serviceAccountPrivateKey);
  }

  isConfigured() {
    return this.hasPin() && this.hasFirebaseTokenSigner();
  }

  getPinClaimVersion() {
    return this.pinVersion;
  }

  isSessionRevoked(sessionId) {
    if (!sessionId || typeof sessionId !== "string") return false;
    this.pruneRevokedSessions();
    const expiresAt = this.revokedSessions.get(sessionId);
    return typeof expiresAt === "number" && expiresAt > this.nowFn();
  }

  revokeSession(sessionId, ttlMs = this.sessionTtlMs) {
    if (!sessionId || typeof sessionId !== "string") return false;
    const cleanId = sessionId.trim().slice(0, 128);
    if (!cleanId) return false;
    this.pruneRevokedSessions();
    this.revokedSessions.set(cleanId, this.nowFn() + Math.max(60_000, ttlMs));
    return true;
  }

  pruneRevokedSessions() {
    const now = this.nowFn();
    for (const [sid, exp] of this.revokedSessions.entries()) {
      if (exp <= now) this.revokedSessions.delete(sid);
    }
  }

  checkLockout(bucketKey) {
    const now = this.nowFn();
    const record = this.failedStreaks.get(bucketKey);
    if (record && record.lockedUntil > now) {
      const retryAfterSeconds = Math.max(1, Math.ceil((record.lockedUntil - now) / 1000));
      const err = new BackendError(
        `Too many failed admin login attempts. Account locked temporarily for ${Math.ceil(retryAfterSeconds / 60)} minute(s).`,
        {
          statusCode: 429,
          code: "ADMIN_LOCKED_OUT",
          details: { retryAfterSeconds },
        }
      );
      throw err;
    }
    if (record && record.lockedUntil > 0 && record.lockedUntil <= now) {
      this.failedStreaks.delete(bucketKey);
    }
  }

  recordFailure(bucketKey) {
    const now = this.nowFn();
    const existing = this.failedStreaks.get(bucketKey) || { count: 0, lockedUntil: 0 };
    if (existing.lockedUntil > 0 && existing.lockedUntil <= now) {
      existing.count = 0;
      existing.lockedUntil = 0;
    }
    existing.count += 1;
    if (existing.count >= this.maxFailedAttempts) {
      existing.lockedUntil = now + this.lockoutMs;
    }
    this.failedStreaks.set(bucketKey, existing);
    return existing;
  }

  clearFailures(bucketKey) {
    this.failedStreaks.delete(bucketKey);
  }

  checkRateLimit(bucketKey, max) {
    const now = this.nowFn();
    const cutoff = now - this.windowMs;
    const recent = (this.attempts.get(bucketKey) || []).filter((ts) => ts > cutoff);
    if (recent.length >= max) {
      throw new RateLimitError("Too many attempts. Try again in an hour.");
    }
    recent.push(now);
    this.attempts.set(bucketKey, recent);
  }

  safeDigestEquals(prefix, value, expectedDigest) {
    if (!expectedDigest) return true;
    const candidate = crypto
      .createHmac("sha256", this.hmacKey)
      .update(`${prefix}:${value}`, "utf8")
      .digest();
    return candidate.length === expectedDigest.length && crypto.timingSafeEqual(candidate, expectedDigest);
  }

  async verifyPin({ rawPin, rawAdminName, rawMobileNumber, clientKey = "local-client", requireDetailsIfConfigured = true } = {}) {
    if (!this.isConfigured()) {
      throw new BackendError(
        "Admin code login is not configured on the backend (ADMIN_PIN, OWNER_EMAIL, and Firebase service account required).",
        {
          statusCode: 503,
          code: "ADMIN_PIN_NOT_CONFIGURED",
        }
      );
    }

    const ipKey = `ip:${clientKey}`;
    this.checkLockout(ipKey);
    this.checkLockout("global");
    this.checkRateLimit(ipKey, this.maxPerIpPerHour);
    this.checkRateLimit("global", this.maxGlobalPerHour);

    const pin = typeof rawPin === "string" ? rawPin.trim() : "";
    const submittedName = typeof rawAdminName === "string" ? rawAdminName.trim() : "";
    const submittedMobile = normalizeMobileNumber(rawMobileNumber);

    const pinLengthValid = pin.length > 0 && pin.length <= 64;
    const pinMatches = pinLengthValid && this.safeDigestEquals("pin", pin, this.pinDigest);

    // If ADMIN_NAME / OWNER_PHONE are configured on server AND the caller uses the Admin Login endpoint,
    // verify them with constant-time comparison alongside the PIN (never grant access without the PIN).
    const nameMatches = !requireDetailsIfConfigured || !this.nameDigest
      ? true
      : (submittedName.length > 0 && submittedName.length <= 80 && this.safeDigestEquals("name", submittedName.toLowerCase(), this.nameDigest));

    const phoneMatches = !requireDetailsIfConfigured || !this.phoneDigest
      ? true
      : (E164_LIKE_REGEX.test(submittedMobile) && this.phoneDigestMatch(submittedMobile));

    // Always evaluate all comparisons to reduce timing signals, never reveal which field failed.
    const allValid = Boolean(pinMatches && nameMatches && phoneMatches);
    if (!allValid) {
      const ipStreak = this.recordFailure(ipKey);
      this.recordFailure("global");
      if (ipStreak.lockedUntil > this.nowFn()) {
        const retryAfterSeconds = Math.max(1, Math.ceil((ipStreak.lockedUntil - this.nowFn()) / 1000));
        throw new BackendError(
          `Too many failed admin login attempts. Account locked temporarily for ${Math.ceil(retryAfterSeconds / 60)} minute(s).`,
          {
            statusCode: 429,
            code: "ADMIN_LOCKED_OUT",
            details: { retryAfterSeconds },
          }
        );
      }
      const attemptsRemaining = Math.max(0, this.maxFailedAttempts - ipStreak.count);
      throw new BackendError("Invalid administrator credentials.", {
        statusCode: 400,
        code: "ADMIN_INVALID_CREDENTIALS",
        details: { attemptsRemaining },
      });
    }

    this.clearFailures(ipKey);

    const uid = deriveOwnerPinUid(this.ownerEmail);
    const sessionId = `adm_${crypto.randomBytes(16).toString("hex")}`;
    const displayAdminName = this.adminName || submittedName.slice(0, 80) || "Administrator";
    const maskedMobile = maskMobile(submittedMobile || this.normalizedOwnerPhone);

    const claims = {
      email: this.ownerEmail,
      email_verified: true,
      role: "owner",
      owner_auth: "pin",
      pin_ver: this.pinVersion,
      sid: sessionId,
      admin_name: displayAdminName,
    };

    const customToken = await this.mintCustomToken({ uid, claims });
    return {
      ok: true,
      uid,
      role: "owner",
      sessionId,
      adminName: displayAdminName,
      maskedMobile,
      customToken,
    };
  }

  phoneDigestMatch(normalizedSubmitted) {
    if (!this.phoneDigest) return true;
    const direct = this.safeDigestEquals("phone", normalizedSubmitted, this.phoneDigest);
    if (direct) return true;
    // Allow matching without leading '+' if server OWNER_PHONE has '+' and user omitted '+' (or vice versa)
    const alt = normalizedSubmitted.startsWith("+")
      ? normalizedSubmitted.slice(1)
      : `+${normalizedSubmitted}`;
    return this.safeDigestEquals("phone", alt, this.phoneDigest);
  }

  async mintCustomToken({ uid, claims }) {
    if (this.mintCustomTokenImpl) {
      return this.mintCustomTokenImpl({ uid, claims });
    }
    const nowSec = Math.floor(this.nowFn() / 1000);
    const header = base64UrlJson({ alg: "RS256", typ: "JWT" });
    const payload = base64UrlJson({
      iss: this.serviceAccountClientEmail,
      sub: this.serviceAccountClientEmail,
      aud: FIREBASE_CUSTOM_TOKEN_AUDIENCE,
      iat: nowSec,
      exp: nowSec + Math.floor(this.sessionTtlMs / 1000),
      uid,
      claims,
    });
    const signingInput = `${header}.${payload}`;
    const signature = crypto.sign("RSA-SHA256", Buffer.from(signingInput, "utf8"), this.serviceAccountPrivateKey);
    return `${signingInput}.${base64UrlBuffer(signature)}`;
  }
}

export function deriveOwnerPinUid(normalizedEmail) {
  const digest = crypto.createHash("sha256").update(`owner:${normalizedEmail}`, "utf8").digest("hex");
  return `owner_${digest.slice(0, 28)}`;
}

function maskMobile(normalized) {
  if (!normalized || normalized.length < 4) return "";
  const last4 = normalized.slice(-4);
  return `${"*".repeat(Math.max(4, normalized.length - 4))}${last4}`;
}

function base64UrlJson(obj) {
  return base64UrlBuffer(Buffer.from(JSON.stringify(obj), "utf8"));
}

function base64UrlBuffer(buf) {
  return buf.toString("base64").replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}
