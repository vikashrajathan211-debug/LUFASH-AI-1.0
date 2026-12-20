import crypto from "node:crypto";
import fs from "node:fs/promises";
import path from "node:path";
import {
  ForbiddenError,
  NotFoundError,
  UploadValidationError,
} from "../errors/ErrorHandlingSystem.mjs";

const ALLOWED_MIME_TYPES = new Map([
  ["image/jpeg", "jpg"],
  ["image/jpg", "jpg"],
  ["image/png", "png"],
  ["image/webp", "webp"],
]);

const ALLOWED_CATEGORIES = new Set(["reference", "first_frame", "last_frame"]);
const SAFE_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

export class FileUploadManager {
  constructor({
    storageRoot = path.resolve(process.cwd(), "storage", "private"),
    maxBytes = Number(process.env.MAX_UPLOAD_BYTES || 10 * 1024 * 1024),
  } = {}) {
    this.storageRoot = path.resolve(storageRoot);
    this.maxBytes = maxBytes;
    this.uploadIndex = new Map();
  }

  async saveImageUpload({ userId, category, mimeType, base64Data, originalName = "" }) {
    assertSafeId(userId, "userId");
    if (!ALLOWED_CATEGORIES.has(category)) {
      throw new UploadValidationError(
        `Invalid upload category "${category}". Allowed: reference, first_frame, last_frame.`
      );
    }

    const rawMime = String(mimeType || "").trim().toLowerCase();
    const normalizedMime = rawMime === "image/jpg" ? "image/jpeg" : rawMime;
    const ext = ALLOWED_MIME_TYPES.get(normalizedMime);
    if (!ext) {
      throw new UploadValidationError("Unsupported image type. Allowed: JPG, JPEG, PNG, WEBP.");
    }

    if (typeof base64Data !== "string" || base64Data.trim().length === 0) {
      throw new UploadValidationError("Uploaded image data is empty.");
    }

    const buffer = Buffer.from(base64Data.trim(), "base64");
    if (buffer.byteLength === 0) {
      throw new UploadValidationError("Decoded image upload is empty.");
    }
    if (buffer.byteLength > this.maxBytes) {
      throw new UploadValidationError(
        `Image exceeds maximum upload limit of ${Math.round(this.maxBytes / (1024 * 1024))} MB.`
      );
    }
    if (!matchesImageMagicBytes(buffer, normalizedMime)) {
      throw new UploadValidationError("File bytes do not match declared image MIME type.");
    }

    const uploadId = `upl_${crypto.randomUUID().replace(/-/g, "")}`;
    const userInputsDir = path.resolve(this.storageRoot, userId, "inputs");
    const targetPath = path.resolve(userInputsDir, `${uploadId}.${ext}`);

    if (!targetPath.startsWith(userInputsDir + path.sep)) {
      throw new UploadValidationError("Invalid upload storage path.");
    }

    await fs.mkdir(userInputsDir, { recursive: true });
    await fs.writeFile(targetPath, buffer, { mode: 0o600 });

    const record = {
      uploadId,
      userId,
      category,
      mimeType: normalizedMime,
      byteLength: buffer.byteLength,
      originalName: String(originalName || "").slice(0, 120),
      privatePath: targetPath,
      createdAt: new Date().toISOString(),
    };
    this.uploadIndex.set(uploadId, record);

    return {
      uploadId: record.uploadId,
      category: record.category,
      mimeType: record.mimeType,
      byteLength: record.byteLength,
      createdAt: record.createdAt,
    };
  }

  async resolveOwnedUploadBase64({ userId, uploadId }) {
    assertSafeId(userId, "userId");
    assertSafeId(uploadId, "uploadId");

    const record = this.uploadIndex.get(uploadId);
    if (!record) {
      throw new NotFoundError(`Uploaded file "${uploadId}" was not found.`);
    }
    if (record.userId !== userId) {
      throw new ForbiddenError("You cannot reference another user's private uploaded image.");
    }

    const userInputsDir = path.resolve(this.storageRoot, userId, "inputs");
    const resolved = path.resolve(record.privatePath);
    if (!resolved.startsWith(userInputsDir + path.sep)) {
      throw new ForbiddenError("Access outside user private storage is denied.");
    }

    const bytes = await fs.readFile(resolved);
    return {
      uploadId: record.uploadId,
      mimeType: record.mimeType,
      byteLength: bytes.byteLength,
      base64: bytes.toString("base64"),
    };
  }

  async transferUploadsToUser({ fromUserId, toUserId }) {
    assertSafeId(fromUserId, "fromUserId");
    assertSafeId(toUserId, "toUserId");
    if (fromUserId === toUserId) return 0;

    const fromDir = path.resolve(this.storageRoot, fromUserId, "inputs");
    const toDir = path.resolve(this.storageRoot, toUserId, "inputs");
    let movedCount = 0;

    for (const [uploadId, record] of this.uploadIndex.entries()) {
      if (record.userId !== fromUserId) continue;
      const sourcePath = path.resolve(record.privatePath);
      if (!sourcePath.startsWith(fromDir + path.sep)) continue;
      const fileName = path.basename(sourcePath);
      const destPath = path.resolve(toDir, fileName);
      if (!destPath.startsWith(toDir + path.sep)) continue;

      try {
        await fs.mkdir(toDir, { recursive: true });
        await fs.rename(sourcePath, destPath);
      } catch (err) {
        if (err?.code === "EXDEV") {
          const data = await fs.readFile(sourcePath);
          await fs.writeFile(destPath, data, { mode: 0o600 });
          await fs.unlink(sourcePath);
        } else if (err?.code !== "ENOENT") {
          throw err;
        }
      }
      this.uploadIndex.set(uploadId, {
        ...record,
        userId: toUserId,
        privatePath: destPath,
      });
      movedCount += 1;
    }
    return movedCount;
  }
}

function assertSafeId(value, label) {
  if (typeof value !== "string" || !SAFE_ID_REGEX.test(value)) {
    throw new UploadValidationError(`Invalid ${label}.`);
  }
}

function matchesImageMagicBytes(buf, mimeType) {
  if (buf.byteLength < 12) return false;
  if (mimeType === "image/jpeg") {
    return buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff;
  }
  if (mimeType === "image/png") {
    return buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47;
  }
  if (mimeType === "image/webp") {
    return (
      buf.subarray(0, 4).toString("ascii") === "RIFF" &&
      buf.subarray(8, 12).toString("ascii") === "WEBP"
    );
  }
  return false;
}
