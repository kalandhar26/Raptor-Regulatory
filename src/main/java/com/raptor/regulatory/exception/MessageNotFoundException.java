package com.raptor.regulatory.exception;

public class MessageNotFoundException extends RaptorException {
    public MessageNotFoundException(String ref) {
        super("Message not found: " + ref, "MESSAGE_NOT_FOUND", 404, ref);
    }
}
