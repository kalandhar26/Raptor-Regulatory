package com.raptor.regulatory.exception;

public class MessageProcessingException extends RaptorException {
    public MessageProcessingException(String message, String raptorRef) {
        super(message, "MESSAGE_PROCESSING_ERROR", 500, raptorRef);
    }

    public MessageProcessingException(String message, String raptorRef, Throwable cause) {
        super(message, "MESSAGE_PROCESSING_ERROR", 500, raptorRef, cause);
    }
}
