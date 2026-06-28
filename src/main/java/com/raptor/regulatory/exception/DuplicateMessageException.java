package com.raptor.regulatory.exception;

public class DuplicateMessageException extends RaptorException {
    public DuplicateMessageException(String idempotencyKey, String existingRef) {
        super("Duplicate message for idempotency key: " + idempotencyKey,
              "DUPLICATE_MESSAGE", 409, existingRef);
    }
}
