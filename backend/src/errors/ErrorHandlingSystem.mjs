export class BackendError extends Error {
  constructor(message, { statusCode = 500, code = "INTERNAL_ERROR", details = null } = {}) {
    super(message);
    this.name = this.constructor.name;
    this.statusCode = statusCode;
    this.code = code;
    this.details = details;
  }
}

export class ValidationError extends BackendError {
  constructor(message, details = null) {
    super(message, { statusCode: 400, code: "VALIDATION_ERROR", details });
  }
}

export class UploadValidationError extends BackendError {
  constructor(message, details = null) {
    super(message, { statusCode: 400, code: "UPLOAD_VALIDATION_ERROR", details });
  }
}

export class UnauthorizedError extends BackendError {
  constructor(message = "Authentication required.") {
    super(message, { statusCode: 401, code: "UNAUTHORIZED" });
  }
}

export class ForbiddenError extends BackendError {
  constructor(message = "You do not have permission to access this resource.") {
    super(message, { statusCode: 403, code: "FORBIDDEN" });
  }
}

export class NotFoundError extends BackendError {
  constructor(message = "Requested resource was not found.") {
    super(message, { statusCode: 404, code: "NOT_FOUND" });
  }
}

export class RateLimitError extends BackendError {
  constructor(message = "Too many requests. Please wait before submitting again.") {
    super(message, { statusCode: 429, code: "RATE_LIMIT_EXCEEDED" });
  }
}

export class GpuNotConfiguredError extends BackendError {
  constructor(
    message = "Video generation is not yet available because the Lufash 1.0 GPU model server is not configured."
  ) {
    super(message, { statusCode: 503, code: "GPU_SERVER_NOT_CONFIGURED" });
  }
}

export class GpuServerError extends BackendError {
  constructor(message = "Lufash 1.0 GPU server request failed.", { statusCode = 502, details = null } = {}) {
    super(message, { statusCode, code: "GPU_SERVER_ERROR", details });
  }
}

export class InvalidEmailError extends BackendError {
  constructor(message = "Please enter a valid email address.") {
    super(message, { statusCode: 400, code: "INVALID_EMAIL" });
  }
}

export class OtpCooldownError extends BackendError {
  constructor(retryAfterSeconds) {
    super(`Please wait ${retryAfterSeconds}s before requesting another OTP.`, {
      statusCode: 429,
      code: "OTP_COOLDOWN_ACTIVE",
      details: { retryAfterSeconds },
    });
  }
}

export class OtpIncorrectError extends BackendError {
  constructor(attemptsRemaining) {
    super(
      attemptsRemaining > 0
        ? `Incorrect 6-digit OTP. ${attemptsRemaining} attempt${attemptsRemaining === 1 ? "" : "s"} remaining.`
        : "Incorrect 6-digit OTP.",
      {
        statusCode: 400,
        code: "OTP_INCORRECT",
        details: { attemptsRemaining },
      }
    );
  }
}

export class OtpExpiredError extends BackendError {
  constructor(message = "This OTP has expired or was not requested. Tap Resend OTP to receive a new code.") {
    super(message, { statusCode: 400, code: "OTP_EXPIRED" });
  }
}

export class OtpAttemptsExceededError extends BackendError {
  constructor(message = "Too many incorrect OTP attempts. Please request a new 6-digit OTP.") {
    super(message, { statusCode: 429, code: "OTP_ATTEMPTS_EXCEEDED" });
  }
}

export class EmailOtpNotConfiguredError extends BackendError {
  constructor(
    message = "Email OTP service is not configured on the backend yet. Set EMAIL_FROM, SMTP or RESEND_API_KEY, and FIREBASE_SERVICE_ACCOUNT credentials in backend/.env."
  ) {
    super(message, { statusCode: 503, code: "EMAIL_OTP_NOT_CONFIGURED" });
  }
}

export function formatErrorResponse(err) {
  if (err instanceof BackendError) {
    return {
      statusCode: err.statusCode,
      body: {
        error: {
          code: err.code,
          message: err.message,
          ...(err.details ? { details: err.details } : {}),
        },
      },
    };
  }

  return {
    statusCode: 500,
    body: {
      error: {
        code: "INTERNAL_ERROR",
        message: "An unexpected backend error occurred.",
      },
    },
  };
}
