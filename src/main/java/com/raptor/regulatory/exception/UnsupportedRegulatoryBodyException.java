package com.raptor.regulatory.exception;

import com.raptor.regulatory.domain.enums.RegulatoryBody;

public class UnsupportedRegulatoryBodyException extends RaptorException {
    public UnsupportedRegulatoryBodyException(RegulatoryBody body) {
        super("No adapter registered for regulatory body: " + body,
              "UNSUPPORTED_REGULATORY_BODY", 400, "N/A");
    }

    public UnsupportedRegulatoryBodyException(String body) {
        super("No adapter registered for regulatory body: " + body,
              "UNSUPPORTED_REGULATORY_BODY", 400, "N/A");
    }
}
