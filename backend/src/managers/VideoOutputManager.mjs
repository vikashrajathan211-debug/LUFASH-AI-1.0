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

  async transferVideoOutputToUser({ fromUserId, toUserId, job }) {
    assertSafeId(fromUserId, "fromUserId");
    assertSafeId(toUserId, "toUserId");
    if (!job?.videoOutputPath || fromUserId === toUserId) {
      return { videoOutputPath: job?.videoOutputPath || null, videoOutputRef: job?.videoOutputRef || null };
    }
    const fromDir = path.resolve(this.storageRoot, fromUserId, "outputs");
    const toDir = path.resolve(this.storageRoot, toUserId, "outputs");
    const sourcePath = path.resolve(job.videoOutputPath);
    if (!sourcePath.startsWith(fromDir + path.sep)) {
      throw new ForbiddenError("Invalid source video path during migration.");
    }
    const destPath = path.resolve(toDir, `${job.jobId}.mp4`);
    if (!destPath.startsWith(toDir + path.sep)) {
      throw new ForbiddenError("Invalid destination video path during migration.");
    }

    await fs.mkdir(toDir, { recursive: true });
    try {
      await fs.rename(sourcePath, destPath);
    } catch (err) {
      if (err?.code === "EXDEV") {
        const data = await fs.readFile(sourcePath);
        await fs.writeFile(destPath, data, { mode: 0o600 });
        await fs.unlink(sourcePath);
      } else if (err?.code !== "ENOENT") {
        throw err;
      } else {
        return { videoOutputPath: null, videoOutputRef: null };
      }
    }

    return {
      videoOutputPath: destPath,
      videoOutputRef: `private://users/${toUserId}/outputs/${job.jobId}.mp4`,
    };
  }
}

function assertSafeId(value, label) {
  if (typeof value !== "string" || !SAFE_ID_REGEX.test(value)) {
    throw new UploadValidationError(`Invalid ${label}.`);
  }
}
