package com.businessmanagementplateform.backend.exception;

/** Refused for a while (HTTP 429, with a Retry-After header). */
public class TooManyRequestsException extends RuntimeException {

    private final ErrorCode code;
    private final long retryAfterSeconds;

    public TooManyRequestsException(ErrorCode code, String message, long retryAfterSeconds) {
        super(message);
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public ErrorCode getCode() {
        return code;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
