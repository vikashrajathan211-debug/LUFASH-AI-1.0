import crypto from "node:crypto";
import {
  BackendError,
  RateLimitError,
  ValidationError,
} from "../errors/ErrorHandlingSystem.mjs";

const EMAIL_REGEX = /^[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+$/;
const FIREBASE_CUSTOM_TOKEN_AUDIENCE =
  "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit";

export class AdminPinAuthManager {
  constructor({
    adminPin = process.env.ADMIN_PIN || "",
    ownerEmail = process.env.OWNER_EMAIL || "",
    serviceAccountClientEmail = process.env.FIREBASE_SERVICE_ACCOUNT_CLIENT_EMAIL || "",
    serviceAccountPrivateKey = (process.env.FIREBASE_SERVICE_ACCOUNT_PRIVATE_KEY || "").replace(/\\n/g, "\n"),
    mintCustomTokenImpl = null,
    maxPerIpPerHour = 5,
    maxGlobalPerHour = 15,
    windowMs = 60 * 60 * 1000,
    nowFn = () => Date.now(),
  } = {}) {
    this.ownerEmail = String(ownerEmail || "").trim().toLowerCase();
    this.serviceAccountClientEmail = String(serviceAccountClientEmail || "").trim();
    this.serviceAccountPrivateKey = String(serviceAccountPrivateKey || "").trim();
    this.mintCustomTokenImpl = mintCustomTokenImpl;
    this.maxPerIpPerHour = maxPerIpPerHour;
    this.maxGlobalPerHour = maxGlobalPerHour;
    this.windowMs = windowMs;
    this.nowFn = nowFn;
    this.attempts = new Map();

    const cleanPin = typeof adminPin === "string" ? adminPin.trim() : "";
    this.hmacKey = crypto.randomBytes(32);
    this.pinDigest = cleanPin
      ? crypto.createHmac("sha256", this.hmacKey).update(cleanPin, "utf8").digest()
      : null;
    const versionKey = this.serviceAccountPrivateKey || this.hmacKey;
    this.pinVersion = cleanPin
      ? crypto.createHmac("sha256", versionKey).update(`pin-ver:${cleanPin}`, "utf8").digest("hex").slice(0, 16)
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

  async verifyPin({ rawPin, clientKey = "local-client" } = {}) {
    if (!this.isConfigured()) {
      throw new BackendError("Admin code login is not configured on the backend (ADMIN_PIN, OWNER_EMAIL, service account).", {
        statusCode: 503,
        code: "ADMIN_PIN_NOT_CONFIGURED",
      });
    }

    this.checkRateLimit(`ip:${clientKey}`, this.maxPerIpPerHour);
    this.checkRateLimit("global", this.maxGlobalPerHour);

    const pin = typeof rawPin === "string" ? rawPin.trim() : "";
    if (!pin || pin.length > 64) {
      throw new ValidationError("Wrong code");
    }

    const candidate = crypto.createHmac("sha256", this.hmacKey).update(pin, "utf8").digest();
    const matches =
      candidate.length === this.pinDigest.length &&
      crypto.timingSafeEqual(candidate, this.pinDigest);
    if (!matches) {
      throw new ValidationError("Wrong code");
    }

    const uid = deriveOwnerPinUid(this.ownerEmail);
    const claims = {
      email: this.ownerEmail,
      email_verified: true,
      role: "owner",
      owner_auth: "pin",
      pin_ver: this.pinVersion,
    };

    const customToken = await this.mintCustomToken({ uid, claims });
    return { ok: true, uid, role: "owner", customToken };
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
      exp: nowSec + 3600,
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

function base64UrlJson(obj) {
  return base64UrlBuffer(Buffer.from(JSON.stringify(obj), "utf8"));
}

function base64UrlBuffer(buf) {
  return buf.toString("base64").replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}
