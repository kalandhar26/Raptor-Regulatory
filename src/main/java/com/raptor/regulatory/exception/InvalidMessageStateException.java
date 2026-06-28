package com.raptor.regulatory.exception;

public class InvalidMessageStateException extends RaptorException {
    public InvalidMessageStateException(String message, String raptorRef) {
        super(message, "INVALID_MESSAGE_STATE", 409, raptorRef);
    }
}
