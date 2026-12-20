import crypto from "node:crypto";
import { BackendError, UnauthorizedError, ValidationError } from "../errors/ErrorHandlingSystem.mjs";

const GUEST_ID_REGEX = /^guest_[a-zA-Z0-9_-]{8,64}$/;
const TOKEN_PREFIX = "guest_tok.";
const DEFAULT_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days

/**
 * Server-side Anonymous Guest Session Manager.
 *
 * Issues unique `guest_<uuid>` identities and HMAC-SHA256 signed bearer tokens
 * so guests can upload images, generate videos, and retrieve their own job history
 * without Google Sign-In or exposing any server secrets.
 */
export class GuestSessionManager {
  constructor({
    signingSecret = process.env.GUEST_SESSION_SECRET || "",
    ttlMs = DEFAULT_TTL_MS,
  } = {}) {
    const cleanSecret = String(signingSecret || "").trim();
    this.signingSecret = cleanSecret || crypto.randomBytes(32).toString("hex");
    this.ttlMs = Number.isFinite(ttlMs) && ttlMs > 60_000 ? ttlMs : DEFAULT_TTL_MS;
    this.linkedGuests = new Map(); // guestId -> { userId, linkedAt }
  }

  isGuestToken(token) {
    return typeof token === "string" && token.startsWith(TOKEN_PREFIX);
  }

  isValidGuestId(guestId) {
    return typeof guestId === "string" && GUEST_ID_REGEX.test(guestId.trim());
  }

  createOrRefreshSession({ requestedGuestId = "" } = {}) {
    const cleanRequested = String(requestedGuestId || "").trim();
    let guestId;
    if (cleanRequested) {
      if (!this.isValidGuestId(cleanRequested)) {
        throw new ValidationError("Invalid guestId format.");
      }
      if (this.linkedGuests.has(cleanRequested)) {
        // Previously upgraded guest IDs must issue a fresh guest identity.
        guestId = this.generateGuestId();
      } else {
        guestId = cleanRequested;
      }
    } else {
      guestId = this.generateGuestId();
    }

    const issuedAt = Date.now();
    const expiresAt = issuedAt + this.ttlMs;
    const payload = Buffer.from(
      JSON.stringify({
        sub: guestId,
        iat: issuedAt,
        exp: expiresAt,
        jti: crypto.randomUUID(),
        kind: "guest",
      }),
      "utf8"
    ).toString("base64url");

    const sig = this.sign(payload);
    return {
      guestId,
      token: `${TOKEN_PREFIX}${payload}.${sig}`,
      expiresAt: new Date(expiresAt).toISOString(),
      isGuest: true,
    };
  }

  verifyGuestToken(token) {
    if (!this.isGuestToken(token)) {
      throw new UnauthorizedError("Invalid guest session token.");
    }
    const body = token.slice(TOKEN_PREFIX.length);
    const parts = body.split(".");
    if (parts.length !== 2 || !parts[0] || !parts[1]) {
      throw new UnauthorizedError("Malformed guest session token.");
    }

    const [payloadB64, providedSig] = parts;
    const expectedSig = this.sign(payloadB64);
    const providedBuf = Buffer.from(providedSig, "utf8");
    const expectedBuf = Buffer.from(expectedSig, "utf8");
    if (
      providedBuf.byteLength !== expectedBuf.byteLength ||
      !crypto.timingSafeEqual(providedBuf, expectedBuf)
    ) {
      throw new UnauthorizedError("Guest session signature verification failed.");
    }

    let claims;
    try {
      claims = JSON.parse(Buffer.from(payloadB64, "base64url").toString("utf8"));
    } catch {
      throw new UnauthorizedError("Invalid guest session payload.");
    }

    if (
      !claims ||
      claims.kind !== "guest" ||
      !this.isValidGuestId(claims.sub) ||
      typeof claims.exp !== "number"
    ) {
      throw new UnauthorizedError("Invalid guest session claims.");
    }
    if (Date.now() > claims.exp) {
      throw new BackendError("Guest session expired. Please refresh your guest session.", {
        statusCode: 401,
        code: "GUEST_SESSION_EXPIRED",
      });
    }

    return {
      uid: claims.sub,
      guestId: claims.sub,
      isGuest: true,
      email: "",
      emailVerified: false,
      phoneNumber: "",
      role: "guest",
      ownerAuth: "guest",
      signInProviders: ["guest"],
    };
  }

  markGuestLinked(guestId, targetUserId) {
    if (this.isValidGuestId(guestId) && targetUserId) {
      this.linkedGuests.set(guestId, {
        userId: targetUserId,
        linkedAt: new Date().toISOString(),
      });
    }
  }

  getLinkedUser(guestId) {
    return this.linkedGuests.get(guestId) || null;
  }

  generateGuestId() {
    return `guest_${crypto.randomUUID().replace(/-/g, "")}`;
  }

  sign(payloadB64) {
    return crypto
      .createHmac("sha256", this.signingSecret)
      .update(payloadB64)
      .digest("base64url");
  }
}
