import assert from "node:assert/strict";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { after, before, test } from "node:test";
import { GpuModelServerAdapter } from "../src/adapters/GpuModelServerAdapter.mjs";
import { createLufashBackendApp } from "../src/server.mjs";

let tempDir;

// Minimal valid 1x1 JPEG header + padding bytes for upload validation tests
const FAKE_VALID_JPEG = Buffer.concat([
  Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]),
  Buffer.alloc(64, 0x42),
]).toString("base64");

function invokeHandler(handler, { method, url, headers = {}, body = null }) {
  return new Promise((resolve) => {
    const req = {
      method,
      url,
      headers,
      body,
      async *[Symbol.asyncIterator]() {},
    };
    const res = {
      statusCode: 200,
      headers: {},
      chunks: [],
      writeHead(code, hdrs = {}) {
        this.statusCode = code;
        this.headers = hdrs;
      },
      end(chunk) {
        if (chunk) {
          this.chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(String(chunk)));
        }
        const rawBuffer = Buffer.concat(this.chunks);
        let json = null;
        try {
          json = JSON.parse(rawBuffer.toString("utf8"));
        } catch {
          json = null;
        }
        resolve({ statusCode: this.statusCode, headers: this.headers, rawBuffer, json });
      },
    };
    handler(req, res);
  });
}

const mockVerifyToken = async (token) => {
  if (token === "alice-token") return { uid: "alice_123", email: "alice@example.com" };
  if (token === "bob-token") return { uid: "bob_456", email: "bob@example.com" };
  throw new Error("Invalid token");
};

before(async () => {
  tempDir = await fs.mkdtemp(path.join(os.tmpdir(), "lufash-backend-test-"));
});

after(async () => {
  if (tempDir) {
    await fs.rm(tempDir, { recursive: true, force: true });
  }
});

test("Health endpoint exposes only Lufash 1.0 and disconnected GPU status by default", async () => {
  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
  });

  const res = await invokeHandler(handler, { method: "GET", url: "/api/v1/health" });
  assert.equal(res.statusCode, 200);
  assert.equal(res.json.model.id, "lufash_1_0");
  assert.equal(res.json.model.displayName, "Lufash 1.0");
  assert.equal(res.json.model.gpuConnected, false);
});

test("Generation returns 503 GPU_SERVER_NOT_CONFIGURED and FAILED job without fake video when GPU server missing", async () => {
  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
  });

  const genRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "TEXT_TO_VIDEO",
      originalPrompt: "Golden hour crane shot over calm desert dunes",
      durationSeconds: 8,
      aspectRatio: "16:9",
      resolution: "1080p",
      model: "lufash_1_0",
    },
  });

  assert.equal(genRes.statusCode, 503);
  assert.equal(genRes.json.error.code, "GPU_SERVER_NOT_CONFIGURED");

  const historyRes = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/videos/history",
    headers: { authorization: "Bearer alice-token" },
  });
  assert.equal(historyRes.statusCode, 200);
  assert.equal(historyRes.json.items.length, 1);
  assert.equal(historyRes.json.items[0].status, "FAILED");
  assert.equal(historyRes.json.items[0].videoUrl, null);
});

test("Validation rejects third-party model spoofing, missing frames, and invalid image bytes", async () => {
  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
  });

  const badModel = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "TEXT_TO_VIDEO",
      originalPrompt: "Ocean wave",
      model: "third_party_model",
    },
  });
  assert.equal(badModel.statusCode, 400);

  const missingFrames = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "FIRST_LAST_FRAME",
      originalPrompt: "Transition",
      model: "lufash_1_0",
    },
  });
  assert.equal(missingFrames.statusCode, 400);

  const spoofedUpload = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/uploads",
    headers: { authorization: "Bearer alice-token" },
    body: {
      category: "first_frame",
      mimeType: "image/jpeg",
      base64Data: Buffer.from("not-a-real-jpeg-file").toString("base64"),
    },
  });
  assert.equal(spoofedUpload.statusCode, 400);
});

test("Full GPU adapter lifecycle, upload ownership isolation, and private MP4 retrieval", async () => {
  const fakeMp4 = Buffer.concat([Buffer.from("ftypisom"), Buffer.alloc(2048, 0x11)]);
  const mockFetch = async (url) => {
    if (url.endsWith("/v1/lufash/generate")) {
      return new Response(JSON.stringify({ remoteJobId: "gpu_99", status: "PROCESSING" }), {
        status: 202,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (url.endsWith("/v1/lufash/jobs/gpu_99")) {
      return new Response(JSON.stringify({ status: "COMPLETED" }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (url.endsWith("/v1/lufash/jobs/gpu_99/output")) {
      return new Response(fakeMp4, { status: 200 });
    }
    return new Response("Not found", { status: 404 });
  };

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({
      serverUrl: "https://gpu.lufash.internal",
      apiKey: "server-secret",
      fetchImpl: mockFetch,
    }),
  });

  // 1. Alice uploads a valid private first_frame
  const uploadRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/uploads",
    headers: { authorization: "Bearer alice-token" },
    body: {
      category: "first_frame",
      mimeType: "image/jpeg",
      base64Data: FAKE_VALID_JPEG,
      originalName: "frame.jpg",
    },
  });
  assert.equal(uploadRes.statusCode, 201);
  const uploadId = uploadRes.json.uploadId;

  // 2. Bob cannot use Alice's private uploadId
  const bobSpoof = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer bob-token" },
    body: {
      mode: "IMAGE_TO_VIDEO",
      originalPrompt: "Animate frame",
      firstFrameUploadId: uploadId,
      model: "lufash_1_0",
    },
  });
  assert.equal(bobSpoof.statusCode, 403);

  // 3. Alice submits IMAGE_TO_VIDEO job
  const genRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "IMAGE_TO_VIDEO",
      originalPrompt: "Slow dolly forward",
      enhancedPrompt: "Slow cinematic dolly forward through warm mist",
      firstFrameUploadId: uploadId,
      durationSeconds: 8,
      aspectRatio: "16:9",
      resolution: "1080p",
      model: "lufash_1_0",
    },
  });
  assert.equal(genRes.statusCode, 202);
  assert.equal(genRes.json.status, "PROCESSING");
  const jobId = genRes.json.jobId;

  // 4. Bob cannot read Alice's job or video
  const bobJob = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${jobId}`,
    headers: { authorization: "Bearer bob-token" },
  });
  assert.equal(bobJob.statusCode, 403);

  // 5. Alice polls job -> transitions to COMPLETED and downloads private video
  const statusRes = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${jobId}`,
    headers: { authorization: "Bearer alice-token" },
  });
  assert.equal(statusRes.statusCode, 200);
  assert.equal(statusRes.json.status, "COMPLETED");
  assert.equal(statusRes.json.videoUrl, `/api/v1/videos/jobs/${jobId}/video`);

  const videoRes = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${jobId}/video`,
    headers: { authorization: "Bearer alice-token" },
  });
  assert.equal(videoRes.statusCode, 200);
  assert.equal(videoRes.headers["Content-Type"], "video/mp4");
  assert.equal(videoRes.rawBuffer.byteLength, fakeMp4.byteLength);
});

test("Email OTP returns 503 when unconfigured and validates email format strictly", async () => {
  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
  });

  const badEmail = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/send-otp",
    body: { email: "not-an-email" },
  });
  assert.equal(badEmail.statusCode, 400);
  assert.equal(badEmail.json.error.code, "INVALID_EMAIL");

  const unconfigured = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/send-otp",
    body: { email: "creator@gmail.com" },
  });
  assert.equal(unconfigured.statusCode, 503);
  assert.equal(unconfigured.json.error.code, "EMAIL_OTP_NOT_CONFIGURED");
});

test("Email OTP sends 6-digit code, enforces cooldown/expiry/attempts, and mints verifiable RS256 Firebase token", async () => {
  const { generateKeyPairSync, createVerify } = await import("node:crypto");
  const { EmailOtpAuthManager } = await import("../src/managers/EmailOtpAuthManager.mjs");

  const { publicKey, privateKey } = generateKeyPairSync("rsa", {
    modulusLength: 2048,
    publicKeyEncoding: { type: "spki", format: "pem" },
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
  });

  let nowMs = 1_700_000_000_000;
  let lastSentOtp = null;
  const emailOtpManager = new EmailOtpAuthManager({
    otpTtlMs: 300_000,
    resendCooldownMs: 60_000,
    maxVerifyAttempts: 3,
    serviceAccountClientEmail: "firebase-adminsdk@gen-lang-client-0883450272.iam.gserviceaccount.com",
    serviceAccountPrivateKey: privateKey,
    nowFn: () => nowMs,
    sendEmailImpl: async ({ code }) => {
      lastSentOtp = code;
    },
  });

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
    emailOtpManager,
  });

  // 1. Send OTP succeeds without leaking OTP in response
  const sendRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/send-otp",
    body: { email: "Creator@Gmail.com" },
  });
  assert.equal(sendRes.statusCode, 200);
  assert.equal(sendRes.json.ok, true);
  assert.match(lastSentOtp, /^\d{6}$/);
  assert.equal(JSON.stringify(sendRes.json).includes(lastSentOtp), false);

  // 2. Resend during 60s cooldown is rejected
  nowMs += 15_000;
  const cooldownRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/send-otp",
    body: { email: "creator@gmail.com" },
  });
  assert.equal(cooldownRes.statusCode, 429);
  assert.equal(cooldownRes.json.error.code, "OTP_COOLDOWN_ACTIVE");

  // 3. Wrong OTP returns OTP_INCORRECT with remaining attempts
  const wrongOtp = lastSentOtp === "000000" ? "111111" : "000000";
  const wrongRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/verify-otp",
    body: { email: "creator@gmail.com", code: wrongOtp },
  });
  assert.equal(wrongRes.statusCode, 400);
  assert.equal(wrongRes.json.error.code, "OTP_INCORRECT");
  assert.equal(wrongRes.json.error.details.attemptsRemaining, 2);

  // 4. Correct OTP returns signed RS256 Firebase custom token and invalidates challenge (single-use)
  const verifyRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/verify-otp",
    body: { email: "creator@gmail.com", code: lastSentOtp },
  });
  assert.equal(verifyRes.statusCode, 200);
  assert.equal(verifyRes.json.ok, true);
  assert.equal(verifyRes.json.email, "creator@gmail.com");

  const [hdrB64, payB64, sigB64] = verifyRes.json.customToken.split(".");
  const verifier = createVerify("RSA-SHA256");
  verifier.update(`${hdrB64}.${payB64}`);
  assert.equal(verifier.verify(publicKey, sigB64, "base64url"), true);
  const claims = JSON.parse(Buffer.from(payB64, "base64url").toString("utf8"));
  assert.equal(claims.claims.email, "creator@gmail.com");
  assert.equal(claims.claims.email_verified, true);

  // 5. Replaying same OTP fails cleanly
  const replayRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/verify-otp",
    body: { email: "creator@gmail.com", code: lastSentOtp },
  });
  assert.equal(replayRes.statusCode, 400);
  assert.equal(replayRes.json.error.code, "OTP_EXPIRED");

  // 6. Expired OTP fails after TTL
  nowMs += 70_000;
  await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/send-otp",
    body: { email: "expired@gmail.com" },
  });
  const expiredCode = lastSentOtp;
  nowMs += 301_000;
  const expiredRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/email/verify-otp",
    body: { email: "expired@gmail.com", code: expiredCode },
  });
  assert.equal(expiredRes.statusCode, 400);
  assert.equal(expiredRes.json.error.code, "OTP_EXPIRED");
});

test("Cinema Mode validates supported lens focal lengths and forwards settings to GPU adapter", async () => {
  let capturedPayload = null;
  const mockFetch = async (url, init) => {
    if (url.endsWith("/v1/lufash/generate")) {
      capturedPayload = JSON.parse(init.body);
      return new Response(JSON.stringify({ remoteJobId: "gpu_cinema_1", status: "PROCESSING" }), {
        status: 202,
        headers: { "Content-Type": "application/json" },
      });
    }
    return new Response("Not found", { status: 404 });
  };

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({
      serverUrl: "https://gpu.lufash.internal",
      apiKey: "server-secret",
      fetchImpl: mockFetch,
    }),
  });

  const invalidLens = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "TEXT_TO_VIDEO",
      originalPrompt: "Moody street shot at dusk",
      durationSeconds: 8,
      aspectRatio: "16:9",
      resolution: "1080p",
      model: "lufash_1_0",
      cinemaMode: true,
      lensMm: "99",
    },
  });
  assert.equal(invalidLens.statusCode, 400);

  const validCinema = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "TEXT_TO_VIDEO",
      originalPrompt: "Moody street shot at dusk",
      durationSeconds: 8,
      aspectRatio: "16:9",
      resolution: "1080p",
      model: "lufash_1_0",
      cinemaMode: true,
      lensMm: "85",
      characterLock: false,
    },
  });
  assert.equal(validCinema.statusCode, 202);
  assert.equal(capturedPayload.cinemaMode, true);
  assert.equal(capturedPayload.lensMm, "85");
  assert.equal(capturedPayload.characterLock, false);
});

test("Owner access allows verified Google OWNER_EMAIL or OWNER_PHONE and blocks unverified or non-Google users", async () => {
  const ownerVerify = async (token) => {
    if (token === "google-owner") {
      return {
        uid: "owner_g",
        email: "owner@gmail.com",
        emailVerified: true,
        phoneNumber: "",
        signInProviders: ["google.com"],
      };
    }
    if (token === "password-same-email") {
      return {
        uid: "imposter_pw",
        email: "owner@gmail.com",
        emailVerified: true,
        phoneNumber: "",
        signInProviders: ["password"],
      };
    }
    if (token === "unverified-google") {
      return {
        uid: "imposter_uv",
        email: "owner@gmail.com",
        emailVerified: false,
        phoneNumber: "",
        signInProviders: ["google.com"],
      };
    }
    if (token === "phone-owner") {
      return {
        uid: "owner_p",
        email: "",
        emailVerified: false,
        phoneNumber: "+918000951663",
        signInProviders: ["phone"],
      };
    }
    throw new Error("Invalid token");
  };

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: ownerVerify,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
    ownerEmail: "owner@gmail.com",
    ownerPhone: "+918000951663",
  });

  const meGoogle = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: "Bearer google-owner" },
  });
  assert.equal(meGoogle.statusCode, 200);
  assert.equal(meGoogle.json.role, "owner");
  assert.equal(meGoogle.json.canGenerate, true);

  const mePhone = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: "Bearer phone-owner" },
  });
  assert.equal(mePhone.statusCode, 200);
  assert.equal(mePhone.json.role, "owner");
  assert.equal(mePhone.json.canGenerate, true);

  const mePw = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: "Bearer password-same-email" },
  });
  assert.equal(mePw.json.role, "user");
  assert.equal(mePw.json.canGenerate, false);

  const blockedGen = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer unverified-google" },
    body: {
      mode: "TEXT_TO_VIDEO",
      originalPrompt: "Test shot",
      model: "lufash_1_0",
    },
  });
  assert.equal(blockedGen.statusCode, 403);
});

test("HiggsfieldVideoAdapter routes identity-locked modes to Soul and validates remote video URL", async () => {
  const { HiggsfieldVideoAdapter } = await import("../src/adapters/ProviderAdapters.mjs");
  const fakeMp4 = Buffer.concat([Buffer.from("ftypisom"), Buffer.alloc(1500, 0x22)]);
  let lastUrl = "";
  let lastBody = null;

  const adapter = new HiggsfieldVideoAdapter({
    apiKeyId: "hf_id",
    apiKeySecret: "hf_secret",
    fetchImpl: async (url, init) => {
      lastUrl = url;
      if (url.endsWith("/soul/v2/standard") || url.endsWith("/cinema-studio/4.0")) {
        lastBody = JSON.parse(init.body);
        return new Response(JSON.stringify({ request_id: "hf_req_1" }), { status: 202 });
      }
      if (url.endsWith("/requests/hf_req_1/status")) {
        return new Response(
          JSON.stringify({
            status: "completed",
            output: { video: { url: "https://cdn.higgsfield.ai/videos/out.mp4" } },
          }),
          { status: 200 }
        );
      }
      if (url === "https://cdn.higgsfield.ai/videos/out.mp4") {
        return new Response(fakeMp4, { status: 200 });
      }
      return new Response("Not found", { status: 404 });
    },
  });

  assert.equal(adapter.isConfigured, true);
  const sub = await adapter.submitGeneration({
    mode: "CHARACTER_REFERENCE",
    characterLock: true,
    prompt: "Portrait in soft rain",
    resolution: "1080p",
    aspectRatio: "9:16",
    durationSeconds: 8,
    cinemaMode: true,
    lensMm: "85",
    referenceImages: [{ mimeType: "image/jpeg", base64: FAKE_VALID_JPEG }],
  });
  assert.equal(sub.remoteJobId, "hf_req_1");
  assert.equal(lastUrl, "https://api.higgsfield.ai/higgsfield-ai/soul/v2/standard");
  assert.equal(lastBody.lens_mm, 85);
  assert.equal(lastBody.reference_images.length, 1);

  const st = await adapter.fetchJobStatus("hf_req_1");
  assert.equal(st.status, "COMPLETED");
  const bytes = await adapter.fetchVideoOutput("hf_req_1", st.videoUrl);
  assert.equal(bytes.byteLength, fakeMp4.byteLength);
});

test("WanVideoAdapter enforces safe workspace ID and blocks disallowed download URLs", async () => {
  const { WanVideoAdapter, validateSafeHttpUrl } = await import("../src/adapters/ProviderAdapters.mjs");

  const invalidWs = new WanVideoAdapter({
    apiKey: "dash_key",
    workspaceId: "bad.host/evil",
    region: "cn-beijing",
  });
  assert.equal(invalidWs.isConfigured, false);

  const wan = new WanVideoAdapter({
    apiKey: "dash_key",
    workspaceId: "ws-12345",
    region: "ap-southeast-1",
    fetchImpl: async (url, init) => {
      if (url.includes("/video-synthesis")) {
        const body = JSON.parse(init.body);
        assert.equal(body.model, "wan2.7-r2v");
        return new Response(JSON.stringify({ output: { task_id: "wan_job_7" } }), { status: 202 });
      }
      return new Response("Not found", { status: 404 });
    },
  });
  assert.equal(wan.isConfigured, true);
  assert.equal(wan.baseHost, "https://ws-12345.ap-southeast-1.maas.aliyuncs.com");

  const res = await wan.submitGeneration({
    mode: "CHARACTER_REFERENCE",
    characterLock: true,
    prompt: "Walk through sunlit corridor",
    resolution: "720p",
    aspectRatio: "16:9",
    durationSeconds: 5,
    referenceImages: [{ mimeType: "image/jpeg", base64: FAKE_VALID_JPEG }],
  });
  assert.equal(res.remoteJobId, "wan_job_7");

  assert.throws(() => validateSafeHttpUrl("http://169.254.169.254/latest/meta-data"));
  assert.throws(() => validateSafeHttpUrl("javascript:alert(1)"));
  assert.equal(validateSafeHttpUrl("https://cdn.example.com/v.mp4"), "https://cdn.example.com/v.mp4");
});

test("AdminPinAuthManager returns 503 when unconfigured, verifies PIN with signed RS256 owner claim, and rate-limits guesses", async () => {
  const { generateKeyPairSync, createVerify } = await import("node:crypto");
  const { AdminPinAuthManager } = await import("../src/managers/AdminPinAuthManager.mjs");

  const unconfiguredApp = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
    adminPin: "",
    ownerEmail: "owner@example.com",
  });
  const res503 = await invokeHandler(unconfiguredApp.handler, {
    method: "POST",
    url: "/api/v1/auth/pin/verify",
    body: { pin: "000000" },
  });
  assert.equal(res503.statusCode, 503);
  assert.equal(res503.json.error.code, "ADMIN_PIN_NOT_CONFIGURED");

  const { publicKey, privateKey } = generateKeyPairSync("rsa", {
    modulusLength: 2048,
    publicKeyEncoding: { type: "spki", format: "pem" },
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
  });

  const testSecretCode = "Test-Pin-Example-842";
  const pinManager = new AdminPinAuthManager({
    adminPin: testSecretCode,
    ownerEmail: "owner@example.com",
    serviceAccountClientEmail: "firebase-adminsdk@gen-lang-client-0883450272.iam.gserviceaccount.com",
    serviceAccountPrivateKey: privateKey,
    maxPerIpPerHour: 3,
    maxGlobalPerHour: 10,
  });

  const pinVer = pinManager.getPinClaimVersion();
  const verifyPinClaims = async (token) => {
    if (token === "pin-owner") {
      return {
        uid: "owner_pin_1",
        email: "owner@example.com",
        emailVerified: true,
        phoneNumber: "",
        role: "owner",
        ownerAuth: "pin",
        pinVer,
        signInProviders: [],
      };
    }
    if (token === "stale-pin-owner") {
      return {
        uid: "owner_pin_old",
        email: "owner@example.com",
        emailVerified: true,
        phoneNumber: "",
        role: "owner",
        ownerAuth: "pin",
        pinVer: "oldversion00",
        signInProviders: [],
      };
    }
    throw new Error("Invalid token");
  };

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: verifyPinClaims,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
    ownerEmail: "owner@example.com",
    adminPinManager: pinManager,
  });

  const wrongRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/pin/verify",
    headers: { "x-forwarded-for": "203.0.113.10" },
    body: { pin: "wrong-code" },
  });
  assert.equal(wrongRes.statusCode, 400);

  const okRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/pin/verify",
    headers: { "x-forwarded-for": "203.0.113.10" },
    body: { pin: testSecretCode },
  });
  assert.equal(okRes.statusCode, 200);
  assert.equal(okRes.json.ok, true);
  assert.equal(okRes.json.role, "owner");

  const [hdrB64, payB64, sigB64] = okRes.json.customToken.split(".");
  const verifier = createVerify("RSA-SHA256");
  verifier.update(`${hdrB64}.${payB64}`);
  assert.equal(verifier.verify(publicKey, sigB64, "base64url"), true);
  const claims = JSON.parse(Buffer.from(payB64, "base64url").toString("utf8"));
  assert.equal(claims.claims.role, "owner");
  assert.equal(claims.claims.owner_auth, "pin");
  assert.equal(claims.claims.pin_ver, pinVer);

  const meValid = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: "Bearer pin-owner" },
  });
  assert.equal(meValid.json.role, "owner");
  assert.equal(meValid.json.canGenerate, true);

  const meStale = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: "Bearer stale-pin-owner" },
  });
  assert.equal(meStale.json.role, "user");
  assert.equal(meStale.json.canGenerate, false);

  await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/pin/verify",
    headers: { "x-forwarded-for": "203.0.113.10" },
    body: { pin: "wrong-code-2" },
  });
  const limitedRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/pin/verify",
    headers: { "x-forwarded-for": "203.0.113.10" },
    body: { pin: testSecretCode },
  });
  assert.equal(limitedRes.statusCode, 429);
});

test("Admin login verifies name/mobile/code, locks out repeated failures, restores after lockout, and revokes sessions on logout", async () => {
  const { generateKeyPairSync, createVerify } = await import("node:crypto");
  const { AdminPinAuthManager } = await import("../src/managers/AdminPinAuthManager.mjs");

  const { publicKey, privateKey } = generateKeyPairSync("rsa", {
    modulusLength: 2048,
    publicKeyEncoding: { type: "spki", format: "pem" },
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
  });

  let nowMs = 1_750_000_000_000;
  const adminSecret = "Admin-Test-Secret-774";
  const adminManager = new AdminPinAuthManager({
    adminPin: adminSecret,
    adminName: "Studio Director",
    ownerPhone: "+919876543210",
    ownerEmail: "director@example.com",
    serviceAccountClientEmail: "firebase-adminsdk@gen-lang-client-0883450272.iam.gserviceaccount.com",
    serviceAccountPrivateKey: privateKey,
    maxFailedAttempts: 3,
    lockoutMs: 15 * 60 * 1000,
    maxPerIpPerHour: 20,
    maxGlobalPerHour: 50,
    nowFn: () => nowMs,
  });

  const pinVer = adminManager.getPinClaimVersion();
  let issuedSessionId = "";

  const verifyAdminToken = async (token) => {
    if (token === "active-admin-token") {
      return {
        uid: "owner_admin_1",
        email: "director@example.com",
        emailVerified: true,
        phoneNumber: "",
        role: "owner",
        ownerAuth: "pin",
        pinVer,
        sessionId: issuedSessionId,
        adminName: "Studio Director",
        signInProviders: [],
      };
    }
    if (token === "normal-user-token") {
      return {
        uid: "regular_user_1",
        email: "user@example.com",
        emailVerified: true,
        phoneNumber: "",
        role: "",
        ownerAuth: "",
        pinVer: "",
        sessionId: "",
        signInProviders: ["google.com"],
      };
    }
    throw new Error("Invalid token");
  };

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: verifyAdminToken,
    gpuAdapter: new GpuModelServerAdapter({ serverUrl: "" }),
    ownerEmail: "director@example.com",
    ownerPhone: "+919876543210",
    adminName: "Studio Director",
    adminPinManager: adminManager,
  });

  // 1. Wrong code with correct name & mobile must fail (never leaks secret)
  const badCodeRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/admin/login",
    headers: { "x-forwarded-for": "198.51.100.5" },
    body: {
      adminName: "Studio Director",
      mobileNumber: "+91 98765 43210",
      pin: "000000",
    },
  });
  assert.equal(badCodeRes.statusCode, 400);
  assert.equal(badCodeRes.json.error.code, "ADMIN_INVALID_CREDENTIALS");
  assert.equal(badCodeRes.json.error.details.attemptsRemaining, 2);
  assert.equal(JSON.stringify(badCodeRes.json).includes(adminSecret), false);

  // 2. Correct code with wrong mobile must fail (mobile cannot be bypassed)
  const badMobileRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/admin/login",
    headers: { "x-forwarded-for": "198.51.100.5" },
    body: {
      adminName: "Studio Director",
      mobileNumber: "+911111111111",
      pin: adminSecret,
    },
  });
  assert.equal(badMobileRes.statusCode, 400);
  assert.equal(badMobileRes.json.error.code, "ADMIN_INVALID_CREDENTIALS");
  assert.equal(badMobileRes.json.error.details.attemptsRemaining, 1);

  // 3. Third failure triggers temporary lockout (HTTP 429 ADMIN_LOCKED_OUT)
  const lockTriggerRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/admin/login",
    headers: { "x-forwarded-for": "198.51.100.5" },
    body: {
      adminName: "Studio Director",
      mobileNumber: "+919876543210",
      pin: "wrong-again",
    },
  });
  assert.equal(lockTriggerRes.statusCode, 429);
  assert.equal(lockTriggerRes.json.error.code, "ADMIN_LOCKED_OUT");
  assert.equal(lockTriggerRes.json.error.details.retryAfterSeconds > 0, true);

  // 4. Even correct credentials are rejected during lockout
  const blockedDuringLockout = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/admin/login",
    headers: { "x-forwarded-for": "198.51.100.5" },
    body: {
      adminName: "Studio Director",
      mobileNumber: "+919876543210",
      pin: adminSecret,
    },
  });
  assert.equal(blockedDuringLockout.statusCode, 429);
  assert.equal(blockedDuringLockout.json.error.code, "ADMIN_LOCKED_OUT");

  // 5. After lockout expires, valid credentials succeed and return signed RS256 owner JWT with sid
  nowMs += 15 * 60 * 1000 + 1000;
  const okRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/admin/login",
    headers: { "x-forwarded-for": "198.51.100.5" },
    body: {
      adminName: "studio director",
      mobileNumber: "+91 98765-43210",
      pin: adminSecret,
    },
  });
  assert.equal(okRes.statusCode, 200);
  assert.equal(okRes.json.ok, true);
  assert.equal(okRes.json.role, "owner");
  assert.equal(okRes.json.adminName, "Studio Director");
  assert.equal(typeof okRes.json.sessionId, "string");
  assert.equal(JSON.stringify(okRes.json).includes(adminSecret), false);
  issuedSessionId = okRes.json.sessionId;

  const [hdrB64, payB64, sigB64] = okRes.json.customToken.split(".");
  const verifier = createVerify("RSA-SHA256");
  verifier.update(`${hdrB64}.${payB64}`);
  assert.equal(verifier.verify(publicKey, sigB64, "base64url"), true);
  const claims = JSON.parse(Buffer.from(payB64, "base64url").toString("utf8"));
  assert.equal(claims.claims.role, "owner");
  assert.equal(claims.claims.sid, issuedSessionId);

  // 6. Active admin session can access /api/v1/me as owner; normal user cannot generate
  const adminMe = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: "Bearer active-admin-token" },
  });
  assert.equal(adminMe.statusCode, 200);
  assert.equal(adminMe.json.isAdmin, true);
  assert.equal(adminMe.json.canGenerate, true);

  const userGenBlocked = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer normal-user-token" },
    body: { mode: "TEXT_TO_VIDEO", originalPrompt: "Test", model: "lufash_1_0" },
  });
  assert.equal(userGenBlocked.statusCode, 403);

  // 7. Logout revokes session server-side immediately; subsequent requests return 401 SESSION_REVOKED
  const logoutRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/admin/logout",
    headers: { authorization: "Bearer active-admin-token" },
  });
  assert.equal(logoutRes.statusCode, 200);
  assert.equal(logoutRes.json.revoked, true);

  const revokedMe = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: "Bearer active-admin-token" },
  });
  assert.equal(revokedMe.statusCode, 401);
  assert.equal(revokedMe.json.error.code, "SESSION_REVOKED");
});

test("Reference uploads allow up to 5 images in order, reject > 5, and pass through real ETA without inventing countdowns", async () => {
  let capturedGenerateBody = null;
  let pollCount = 0;
  const mockFetch = async (url, init) => {
    if (url.endsWith("/v1/lufash/generate")) {
      capturedGenerateBody = JSON.parse(init.body);
      return new Response(
        JSON.stringify({
          remoteJobId: "gpu_refs_5",
          status: "PROCESSING",
          estimatedRemainingSeconds: 155,
        }),
        { status: 202, headers: { "Content-Type": "application/json" } }
      );
    }
    if (url.endsWith("/v1/lufash/jobs/gpu_refs_5")) {
      pollCount += 1;
      const body =
        pollCount === 1
          ? { status: "PROCESSING", estimatedRemainingSeconds: 140 }
          : { status: "PROCESSING" };
      return new Response(JSON.stringify(body), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    return new Response("Not found", { status: 404 });
  };

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({
      serverUrl: "https://gpu.lufash.internal",
      apiKey: "server-secret",
      fetchImpl: mockFetch,
    }),
  });

  // Upload 5 valid references (including image/jpg alias)
  const uploadIds = [];
  for (let i = 0; i < 5; i++) {
    const up = await invokeHandler(handler, {
      method: "POST",
      url: "/api/v1/uploads",
      headers: { authorization: "Bearer alice-token" },
      body: {
        category: "reference",
        mimeType: i === 0 ? "image/jpg" : "image/jpeg",
        base64Data: FAKE_VALID_JPEG,
        originalName: `ref_${i + 1}.jpg`,
      },
    });
    assert.equal(up.statusCode, 201);
    uploadIds.push(up.json.uploadId);
  }

  // Reject 6 reference images explicitly (never silently slice)
  const tooMany = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "REFERENCE_TO_VIDEO",
      originalPrompt: "Keep character consistent",
      model: "lufash_1_0",
      referenceImages: [...uploadIds, uploadIds[0]].map((uploadId) => ({ uploadId, role: "CHARACTER" })),
    },
  });
  assert.equal(tooMany.statusCode, 400);
  assert.match(tooMany.json.error.message, /Maximum 5 images allowed/);

  // Accept all 5 reference images in exact order & expose real backend ETA
  const genRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: "Bearer alice-token" },
    body: {
      mode: "REFERENCE_TO_VIDEO",
      originalPrompt: "Keep character consistent across all 5 views",
      model: "lufash_1_0",
      referenceImages: uploadIds.map((uploadId) => ({ uploadId, role: "CHARACTER" })),
    },
  });
  assert.equal(genRes.statusCode, 202);
  assert.equal(genRes.json.estimatedRemainingSeconds, 155);
  assert.equal(capturedGenerateBody.referenceImages.length, 5);
  assert.deepEqual(
    capturedGenerateBody.referenceImages.map((r) => r.order),
    [0, 1, 2, 3, 4]
  );

  // Poll 1: real backend ETA updated to 140
  const poll1 = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${genRes.json.jobId}`,
    headers: { authorization: "Bearer alice-token" },
  });
  assert.equal(poll1.json.estimatedRemainingSeconds, 140);

  // Poll 2: backend omits ETA -> strictly null (never invented)
  const poll2 = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${genRes.json.jobId}`,
    headers: { authorization: "Bearer alice-token" },
  });
  assert.equal(poll2.json.estimatedRemainingSeconds, null);

  // Health endpoint exposes maxReferenceImages = 5
  const health = await invokeHandler(handler, { method: "GET", url: "/api/v1/health" });
  assert.equal(health.json.model.maxReferenceImages, 5);
});

test("Guest session creates signed token, generates real video with stage/progress, isolates other guests, retries FAILED jobs, and links cleanly to registered user", async () => {
  const fakeMp4 = Buffer.concat([Buffer.from("ftypisom"), Buffer.alloc(1600, 0x33)]);
  let failNextSubmit = true;
  let gpuSubmitCount = 0;

  const mockFetch = async (url) => {
    if (url.endsWith("/v1/lufash/generate")) {
      gpuSubmitCount += 1;
      if (failNextSubmit) {
        failNextSubmit = false;
        return new Response(JSON.stringify({ error: "GPU worker temporarily busy" }), {
          status: 503,
          headers: { "Content-Type": "application/json" },
        });
      }
      return new Response(
        JSON.stringify({
          remoteJobId: `gpu_guest_${gpuSubmitCount}`,
          status: "PROCESSING",
          stage: "RENDERING",
          progressPercent: 25,
          estimatedRemainingSeconds: 90,
        }),
        { status: 202, headers: { "Content-Type": "application/json" } }
      );
    }
    if (url.endsWith(`/v1/lufash/jobs/gpu_guest_${gpuSubmitCount}`)) {
      return new Response(
        JSON.stringify({
          status: "COMPLETED",
          stage: "COMPLETED",
          progressPercent: 100,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }
    if (url.endsWith(`/v1/lufash/jobs/gpu_guest_${gpuSubmitCount}/output`)) {
      return new Response(fakeMp4, { status: 200 });
    }
    return new Response("Not found", { status: 404 });
  };

  const { handler } = createLufashBackendApp({
    storageRoot: tempDir,
    verifyToken: mockVerifyToken,
    gpuAdapter: new GpuModelServerAdapter({
      serverUrl: "https://gpu.lufash.internal",
      apiKey: "server-secret",
      fetchImpl: mockFetch,
    }),
    ownerEmail: "owner@example.com",
    allowGuestGeneration: true,
  });

  // 1. Health endpoint advertises guestModeEnabled
  const health = await invokeHandler(handler, { method: "GET", url: "/api/v1/health" });
  assert.equal(health.json.guestModeEnabled, true);

  // 2. Create guest session A & B
  const guestARes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/guest/session",
    body: { guestId: "guest_alpha_12345678" },
  });
  assert.equal(guestARes.statusCode, 200);
  assert.equal(guestARes.json.guestId, "guest_alpha_12345678");
  assert.match(guestARes.json.token, /^guest_tok\./);

  const guestBRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/guest/session",
    body: { guestId: "guest_beta_87654321" },
  });
  assert.equal(guestBRes.statusCode, 200);

  // 3. Tampered guest token is strictly rejected
  const tampered = `${guestARes.json.token.slice(0, -4)}zzzz`;
  const tamperedMe = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: `Bearer ${tampered}` },
  });
  assert.equal(tamperedMe.statusCode, 401);

  // 4. Guest A can check /me and sees guest role + canGenerate
  const meGuestA = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/me",
    headers: { authorization: `Bearer ${guestARes.json.token}` },
  });
  assert.equal(meGuestA.statusCode, 200);
  assert.equal(meGuestA.json.role, "guest");
  assert.equal(meGuestA.json.isGuest, true);
  assert.equal(meGuestA.json.canGenerate, true);

  // 5. Guest A uploads a reference image
  const upA = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/uploads",
    headers: { authorization: `Bearer ${guestARes.json.token}` },
    body: {
      category: "first_frame",
      mimeType: "image/jpeg",
      base64Data: FAKE_VALID_JPEG,
      originalName: "guest_frame.jpg",
    },
  });
  assert.equal(upA.statusCode, 201);

  // 6. First generation fails on GPU 503 -> recorded as FAILED (never fake success)
  const failGen = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/videos/generate",
    headers: { authorization: `Bearer ${guestARes.json.token}` },
    body: {
      mode: "IMAGE_TO_VIDEO",
      originalPrompt: "Ocean waves at sunrise",
      firstFrameUploadId: upA.json.uploadId,
      model: "lufash_1_0",
    },
  });
  assert.equal(failGen.statusCode, 502);

  const histFail = await invokeHandler(handler, {
    method: "GET",
    url: "/api/v1/videos/history",
    headers: { authorization: `Bearer ${guestARes.json.token}` },
  });
  assert.equal(histFail.json.items.length, 1);
  assert.equal(histFail.json.items[0].status, "FAILED");
  const guestJobId = histFail.json.items[0].jobId;

  // 7. Guest B cannot view or retry Guest A's job
  const guestBPeek = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${guestJobId}`,
    headers: { authorization: `Bearer ${guestBRes.json.token}` },
  });
  assert.equal(guestBPeek.statusCode, 403);

  const guestBRetry = await invokeHandler(handler, {
    method: "POST",
    url: `/api/v1/videos/jobs/${guestJobId}/retry`,
    headers: { authorization: `Bearer ${guestBRes.json.token}` },
  });
  assert.equal(guestBRetry.statusCode, 403);

  // 8. Guest A retries FAILED job -> new queued job returns real progress/stage -> COMPLETED
  const retryOk = await invokeHandler(handler, {
    method: "POST",
    url: `/api/v1/videos/jobs/${guestJobId}/retry`,
    headers: { authorization: `Bearer ${guestARes.json.token}` },
  });
  assert.equal(retryOk.statusCode, 202);
  const retriedJobId = retryOk.json.jobId;
  assert.notEqual(retriedJobId, guestJobId);
  assert.equal(retryOk.json.stage, "RENDERING");
  assert.equal(retryOk.json.progressPercent, 25);
  assert.equal(retryOk.json.estimatedRemainingSeconds, 90);

  const pollComplete = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${retriedJobId}`,
    headers: { authorization: `Bearer ${guestARes.json.token}` },
  });
  assert.equal(pollComplete.statusCode, 200);
  assert.equal(pollComplete.json.status, "COMPLETED");
  assert.equal(pollComplete.json.progressPercent, 100);

  // 9. Another guest cannot link Guest A's token to themselves without a Firebase user token
  const guestLinkReject = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/guest/link",
    headers: { authorization: `Bearer ${guestBRes.json.token}` },
    body: { guestSessionToken: guestARes.json.token },
  });
  assert.equal(guestLinkReject.statusCode, 403);

  // 10. Link Guest A to registered Google user Alice -> transfers both jobs, upload & video
  const linkRes = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/guest/link",
    headers: { authorization: "Bearer alice-token" },
    body: { guestSessionToken: guestARes.json.token },
  });
  assert.equal(linkRes.statusCode, 200);
  assert.equal(linkRes.json.transferredJobs, 2);
  assert.equal(linkRes.json.transferredUploads, 1);

  const aliceJob = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${retriedJobId}`,
    headers: { authorization: "Bearer alice-token" },
  });
  assert.equal(aliceJob.statusCode, 200);
  assert.equal(aliceJob.json.status, "COMPLETED");

  const aliceVideo = await invokeHandler(handler, {
    method: "GET",
    url: `/api/v1/videos/jobs/${retriedJobId}/video`,
    headers: { authorization: "Bearer alice-token" },
  });
  assert.equal(aliceVideo.statusCode, 200);
  assert.equal(aliceVideo.rawBuffer.byteLength, fakeMp4.byteLength);

  // 11. Reusing a linked guestId automatically rotates to a brand-new guest ID
  const rotated = await invokeHandler(handler, {
    method: "POST",
    url: "/api/v1/auth/guest/session",
    body: { guestId: "guest_alpha_12345678" },
  });
  assert.equal(rotated.statusCode, 200);
  assert.notEqual(rotated.json.guestId, "guest_alpha_12345678");
});


