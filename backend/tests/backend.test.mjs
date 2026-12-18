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

