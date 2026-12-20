import { ValidationError } from "../errors/ErrorHandlingSystem.mjs";

export const JOB_STATUS = Object.freeze({
  WAITING: "WAITING",
  PROCESSING: "PROCESSING",
  COMPLETED: "COMPLETED",
  FAILED: "FAILED",
  CANCELLED: "CANCELLED",
});

const TERMINAL_STATUSES = new Set([JOB_STATUS.COMPLETED, JOB_STATUS.FAILED, JOB_STATUS.CANCELLED]);

export class GenerationStatusManager {
  assertValidTransition(currentStatus, nextStatus, { videoOutputRef = "", errorMessage = "" } = {}) {
    if (TERMINAL_STATUSES.has(currentStatus)) {
      throw new ValidationError(
        `Cannot transition job from terminal status "${currentStatus}" to "${nextStatus}".`
      );
    }

    if (nextStatus === JOB_STATUS.COMPLETED && !videoOutputRef) {
      throw new ValidationError(
        "Cannot mark a generation job COMPLETED without a verified video output reference."
      );
    }

    if (nextStatus === JOB_STATUS.FAILED && !errorMessage) {
      throw new ValidationError("Failed jobs must include an explicit error reason.");
    }
  }
}
