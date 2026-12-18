import fs from "node:fs/promises";
import path from "node:path";
import {
  ForbiddenError,
  NotFoundError,
  UploadValidationError,
} from "../errors/ErrorHandlingSystem.mjs";

const SAFE_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

export class VideoOutputManager {
  constructor({
    storageRoot = path.resolve(process.cwd(), "storage", "private"),
  } = {}) {
    this.storageRoot = path.resolve(storageRoot);
  }

  async savePrivateVideoOutput({ userId, jobId, videoBuffer }) {
    assertSafeId(userId, "userId");
    assertSafeId(jobId, "jobId");

    if (!Buffer.isBuffer(videoBuffer) || videoBuffer.byteLength < 1024) {
      throw new UploadValidationError("Generated video output is missing or invalid.");
    }

    const userOutputDir = path.resolve(this.storageRoot, userId, "outputs");
    const targetPath = path.resolve(userOutputDir, `${jobId}.mp4`);

    if (!targetPath.startsWith(userOutputDir + path.sep)) {
      throw new UploadValidationError("Invalid private video output path.");
    }

    await fs.mkdir(userOutputDir, { recursive: true });
    await fs.writeFile(targetPath, videoBuffer, { mode: 0o600 });

    return {
      videoOutputRef: `private://users/${userId}/outputs/${jobId}.mp4`,
      privatePath: targetPath,
      byteLength: videoBuffer.byteLength,
      mimeType: "video/mp4",
    };
  }

  async readOwnedVideoOutput({ userId, job }) {
    if (!job) {
      throw new NotFoundError("Generation job not found.");
    }
    if (job.userId !== userId) {
      throw new ForbiddenError("You do not have permission to access this private video.");
    }
    if (job.status !== "COMPLETED" || !job.videoOutputPath) {
      throw new NotFoundError("Completed video output is not available for this job.");
    }

    const userOutputDir = path.resolve(this.storageRoot, userId, "outputs");
    const resolved = path.resolve(job.videoOutputPath);
    if (!resolved.startsWith(userOutputDir + path.sep)) {
      throw new ForbiddenError("Access outside user private output storage is denied.");
    }

    const bytes = await fs.readFile(resolved);
    return {
      bytes,
      mimeType: "video/mp4",
      filename: `${job.jobId}.mp4`,
    };
  }
}

function assertSafeId(value, label) {
  if (typeof value !== "string" || !SAFE_ID_REGEX.test(value)) {
    throw new UploadValidationError(`Invalid ${label}.`);
  }
}
