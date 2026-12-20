import { execFile } from "node:child_process";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { promisify } from "node:util";

const execFileAsync = promisify(execFile);

let cachedFfprobeAvailable = null;

export async function isFfprobeAvailable() {
  if (cachedFfprobeAvailable !== null) return cachedFfprobeAvailable;
  try {
    await execFileAsync("ffprobe", ["-version"], { timeout: 3_000 });
    cachedFfprobeAvailable = true;
  } catch {
    cachedFfprobeAvailable = false;
  }
  return cachedFfprobeAvailable;
}

/**
 * Lightweight ISO BMFF (MP4) box parser reading real container integrity,
 * duration (from `moov -> mvhd`), and audio handler presence (`hdlr` = `soun`)
 * even when ffprobe is not installed on the server.
 */
export function inspectMp4Buffer(buffer) {
  if (!Buffer.isBuffer(buffer) || buffer.byteLength < 12) {
    return { validMp4: false, durationSeconds: null, hasAudio: null, method: "none" };
  }
  const ftypIndex = buffer.indexOf(Buffer.from("ftyp"));
  if (ftypIndex === -1 || ftypIndex > 16) {
    return { validMp4: false, durationSeconds: null, hasAudio: null, method: "box_parser" };
  }

  let durationSeconds = null;
  const mvhdIdx = buffer.indexOf(Buffer.from("mvhd"));
  if (mvhdIdx !== -1 && mvhdIdx + 28 <= buffer.byteLength) {
    const version = buffer.readUInt8(mvhdIdx + 4);
    if (version === 0 && mvhdIdx + 24 <= buffer.byteLength) {
      const timescale = buffer.readUInt32BE(mvhdIdx + 16);
      const duration = buffer.readUInt32BE(mvhdIdx + 20);
      if (timescale > 0 && duration > 0) {
        durationSeconds = Math.round((duration / timescale) * 100) / 100;
      }
    } else if (version === 1 && mvhdIdx + 36 <= buffer.byteLength) {
      const timescale = buffer.readUInt32BE(mvhdIdx + 24);
      const durationBig = buffer.readBigUInt64BE(mvhdIdx + 28);
      if (timescale > 0 && durationBig > 0n) {
        durationSeconds = Math.round((Number(durationBig) / timescale) * 100) / 100;
      }
    }
  }

  const hasAudio = buffer.indexOf(Buffer.from("soun")) !== -1;
  return {
    validMp4: true,
    durationSeconds,
    hasAudio,
    method: "box_parser",
  };
}

/**
 * Verifies generated MP4 integrity, exact duration, FPS, resolution, and audio track.
 * Uses ffprobe when installed, falling back transparently to the ISO BMFF box parser.
 */
export async function verifyGeneratedVideoBuffer(
  buffer,
  { requestedDurationSeconds = null, toleranceSeconds = 0.75, expectAudio = false } = {}
) {
  const byteLength = Buffer.isBuffer(buffer) ? buffer.byteLength : 0;
  const basic = inspectMp4Buffer(buffer);
  let report = {
    validMp4: basic.validMp4,
    byteLength,
    actualDurationSeconds: basic.durationSeconds,
    requestedDurationSeconds,
    durationMatches: null,
    width: null,
    height: null,
    fps: null,
    hasAudio: basic.hasAudio,
    expectAudio,
    verificationMethod: basic.method,
    warnings: [],
  };

  if (basic.validMp4 && (await isFfprobeAvailable())) {
    const tmpPath = path.join(os.tmpdir(), `lufash_verify_${Date.now()}_${Math.random().toString(16).slice(2)}.mp4`);
    try {
      await fs.writeFile(tmpPath, buffer);
      const { stdout } = await execFileAsync(
        "ffprobe",
        [
          "-v", "error",
          "-print_format", "json",
          "-show_format",
          "-show_streams",
          tmpPath,
        ],
        { timeout: 10_000 }
      );
      const probe = JSON.parse(stdout || "{}");
      const streams = Array.isArray(probe.streams) ? probe.streams : [];
      const videoStream = streams.find((s) => s.codec_type === "video");
      const audioStream = streams.find((s) => s.codec_type === "audio");
      const dur = Number(probe?.format?.duration || videoStream?.duration || NaN);
      let fps = null;
      if (typeof videoStream?.r_frame_rate === "string" && videoStream.r_frame_rate.includes("/")) {
        const [num, den] = videoStream.r_frame_rate.split("/").map(Number);
        if (den > 0 && Number.isFinite(num / den)) fps = Math.round((num / den) * 100) / 100;
      }
      report = {
        ...report,
        validMp4: Boolean(videoStream),
        actualDurationSeconds: Number.isFinite(dur) ? Math.round(dur * 100) / 100 : report.actualDurationSeconds,
        width: Number.isFinite(Number(videoStream?.width)) ? Number(videoStream.width) : null,
        height: Number.isFinite(Number(videoStream?.height)) ? Number(videoStream.height) : null,
        fps,
        hasAudio: Boolean(audioStream),
        verificationMethod: "ffprobe",
      };
    } catch (err) {
      report.validMp4 = false;
      report.warnings.push(`ffprobe check failed: ${err.message}`);
    } finally {
      await fs.rm(tmpPath, { force: true }).catch(() => {});
    }
  }

  if (!report.validMp4) {
    report.warnings.push("Output is not a valid MP4 video container.");
  }

  if (requestedDurationSeconds != null && report.actualDurationSeconds != null) {
    const diff = Math.abs(report.actualDurationSeconds - requestedDurationSeconds);
    report.durationMatches = diff <= toleranceSeconds;
    if (!report.durationMatches) {
      report.warnings.push(
        `Duration mismatch: requested ${requestedDurationSeconds}s, actual ${report.actualDurationSeconds}s.`
      );
    }
  } else if (requestedDurationSeconds != null) {
    report.durationMatches = null;
    report.warnings.push("Actual MP4 duration could not be parsed from container metadata.");
  }

  if (expectAudio && report.hasAudio === false) {
    report.warnings.push("Native audio was requested, but no audio track was found in the MP4.");
  }

  return report;
}
