package com.raptor.regulatory.exception;

import lombok.Getter;

@Getter
public abstract class RaptorException extends RuntimeException {
    private final String errorCode;
    private final int    httpStatus;
    private final String raptorReference;

    protected RaptorException(String message, String errorCode, int httpStatus, String raptorRef) {
        super(message);
        this.errorCode      = errorCode;
        this.httpStatus     = httpStatus;
        this.raptorReference = raptorRef;
    }
    protected RaptorException(String message, String errorCode, int httpStatus,
                               String raptorRef, Throwable cause) {
        super(message, cause);
        this.errorCode      = errorCode;
        this.httpStatus     = httpStatus;
        this.raptorReference = raptorRef;
    }
}
