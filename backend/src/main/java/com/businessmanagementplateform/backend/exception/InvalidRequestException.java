package com.businessmanagementplateform.backend.exception;

/** A request whose parameters are wrong for a business reason (answered 400 with its code). */
public class InvalidRequestException extends RuntimeException {

    private final ErrorCode code;

    public InvalidRequestException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }
}
