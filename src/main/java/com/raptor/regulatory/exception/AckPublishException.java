package com.raptor.regulatory.exception;

public class AckPublishException extends RaptorException {
    public AckPublishException(String message, String raptorRef, Throwable cause) {
        super(message, "ACK_PUBLISH_ERROR", 502, raptorRef, cause);
    }
}
