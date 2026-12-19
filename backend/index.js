
"use strict";

const express = require("express");
const cors = require("cors");
const helmet = require("helmet");
const crypto = require("crypto");

const { initializeApp, getApps } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");

const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret, defineString } =
  require("firebase-functions/params");

if (!getApps().length) {
  initializeApp();
}

// Firebase Secret Manager values
const ADMIN_PIN = defineSecret("ADMIN_PIN");
const OWNER_EMAIL = defineSecret("OWNER_EMAIL");

// Non-secret configuration. Can be blank until video backend exists.
const VIDEO_BACKEND_URL = defineString(
  "VIDEO_BACKEND_URL",
  { default: "" }
);

const app = express();

app.disable("x-powered-by");
app.use(helmet());

app.use(cors({
  origin: true,
  methods: ["GET", "POST", "OPTIONS"],
  allowedHeaders: [
    "Content-Type",
    "Authorization",
    "X-Firebase-AppCheck"
  ],
  maxAge: 3600
}));

app.use(express.json({ limit: "20kb" }));

// Basic in-memory rate limiting.
// For production-wide rate limiting, use a shared store.
const attempts = new Map();

function rateLimit(req, res, next) {
  const key = req.ip || "unknown";
  const now = Date.now();
  const windowMs = 10 * 60 * 1000;
  const maxAttempts = 8;

  let record = attempts.get(key);

  if (!record || now - record.started > windowMs) {
    record = { started: now, count: 0 };
  }

  record.count += 1;
  attempts.set(key, record);

  if (record.count > maxAttempts) {
    return res.status(429).json({
      success: false,
      error: "Too many attempts. Please try again later."
    });
  }

  next();
}

function safeCompare(a, b) {
  const first = Buffer.from(String(a));
  const second = Buffer.from(String(b));

  if (first.length !== second.length) {
    return false;
  }

  return crypto.timingSafeEqual(first, second);
}

app.get("/health", (req, res) => {
  res.status(200).json({
    success: true,
    service: "LUFASH AI Backend",
    status: "online"
  });
});

app.get("/config/status", (req, res) => {
  res.json({
    success: true,
    adminConfigurationAvailable: Boolean(
      ADMIN_PIN.value() && OWNER_EMAIL.value()
    ),
    videoBackendConfigured: Boolean(
      VIDEO_BACKEND_URL.value()
    )
  });
});

// ADMIN LOGIN
app.post("/admin/login", rateLimit, async (req, res) => {
  try {
    const { idToken, pin } = req.body || {};

    if (
      typeof idToken !== "string" ||
      typeof pin !== "string" ||
      !idToken ||
      !pin ||
      pin.length > 128
    ) {
      return res.status(400).json({
        success: false,
        error: "Missing or invalid login information."
      });
    }

    const configuredPin = ADMIN_PIN.value();
    const ownerEmail = OWNER_EMAIL.value();

    if (!configuredPin || !ownerEmail) {
      return res.status(503).json({
        success: false,
        error: "Admin backend configuration is incomplete."
      });
    }

    // Verify Google/Firebase login first.
    const decoded = await getAuth().verifyIdToken(idToken);

    const verifiedEmail = String(decoded.email || "")
      .trim()
      .toLowerCase();

    const expectedEmail = ownerEmail.trim().toLowerCase();

    if (
      !decoded.email_verified ||
      verifiedEmail !== expectedEmail
    ) {
      return res.status(403).json({
        success: false,
        error: "This Google account is not authorized."
      });
    }

    if (!safeCompare(pin, configuredPin)) {
      return res.status(401).json({
        success: false,
        error: "Invalid Admin Login Code."
      });
    }

    // Issue a Firebase Custom Token with admin claims.
    const customToken = await getAuth().createCustomToken(
      decoded.uid,
      {
        admin: true,
        role: "owner"
      }
    );

    return res.status(200).json({
      success: true,
      message: "Admin authentication successful.",
      customToken,
      role: "owner"
    });

  } catch (error) {
    console.error(
      "Admin login failed:",
      error.code || "INTERNAL_ERROR"
    );

    if (
      error.code === "auth/id-token-expired" ||
      error.code === "auth/argument-error" ||
      error.code === "auth/invalid-id-token"
    ) {
      return res.status(401).json({
        success: false,
        error: "Google session expired. Sign in again."
      });
    }

    return res.status(500).json({
      success: false,
      error: "Admin authentication could not be completed."
    });
  }
});

// Example protected admin endpoint.
app.get("/admin/me", async (req, res) => {
  try {
    const header = req.headers.authorization || "";
    const token = header.startsWith("Bearer ")
      ? header.slice(7)
      : "";

    if (!token) {
      return res.status(401).json({
        success: false,
        error: "Authentication required."
      });
    }

    const decoded = await getAuth().verifyIdToken(token);

    if (decoded.admin !== true || decoded.role !== "owner") {
      return res.status(403).json({
        success: false,
        error: "Admin access denied."
      });
    }

    return res.json({
      success: true,
      uid: decoded.uid,
      role: decoded.role
    });

  } catch (error) {
    return res.status(401).json({
      success: false,
      error: "Invalid or expired session."
    });
  }
});

// Generic error handler
app.use((err, req, res, next) => {
  console.error("Backend error:", err.message);

  res.status(err.status || 500).json({
    success: false,
    error: "A server error occurred."
  });
});

exports.api = onRequest(
  {
    region: "asia-south1",
    secrets: [ADMIN_PIN, OWNER_EMAIL]
  },
  app
);
