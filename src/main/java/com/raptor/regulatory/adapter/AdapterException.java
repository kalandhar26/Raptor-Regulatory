package com.raptor.regulatory.adapter;

import com.raptor.regulatory.domain.enums.RegulatoryBody;
import lombok.Getter;

@Getter
public class AdapterException extends RuntimeException {
    private final RegulatoryBody regulatoryBody;
    private final String         raptorReference;
    private final String         stage; // PARSE, VALIDATE, SUBMIT

    public AdapterException(String message, RegulatoryBody body,
                            String raptorRef, String stage) {
        super(message);
        this.regulatoryBody  = body;
        this.raptorReference = raptorRef;
        this.stage           = stage;
    }

    public AdapterException(String message, RegulatoryBody body,
                            String raptorRef, String stage, Throwable cause) {
        super(message, cause);
        this.regulatoryBody  = body;
        this.raptorReference = raptorRef;
        this.stage           = stage;
    }
}
