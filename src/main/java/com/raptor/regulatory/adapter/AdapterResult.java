package com.raptor.regulatory.adapter;

import com.raptor.regulatory.domain.enums.AcknowledgementStatus;
import lombok.*;

/**
 * Result returned by {@link CountryAdapter#submit(com.raptor.regulatory.domain.model.RegulatoryMessage)}.
 * Carries the regulatory body's response in a normalised structure.
 */
@Value
@Builder
public class AdapterResult {

    AcknowledgementStatus status;

    /** Regulatory body's own reference number. */
    String regulatoryReference;

    /** Status/response code from the regulatory body (e.g. "ACCP", "RJCT", "000"). */
    String statusCode;

    /** Human-readable message from the regulatory body. */
    String statusMessage;

    /** Raw response payload for audit storage. */
    String rawResponse;

    /** Whether the settlement was confirmed synchronously or is still pending. */
    boolean synchronousSettlement;

    public static AdapterResult accepted(String regulatoryRef, String code, String rawResponse) {
        return AdapterResult.builder()
            .status(AcknowledgementStatus.ACCEPTED)
            .regulatoryReference(regulatoryRef)
            .statusCode(code)
            .statusMessage("Accepted by regulatory body")
            .rawResponse(rawResponse)
            .synchronousSettlement(false)
            .build();
    }

    public static AdapterResult settled(String regulatoryRef, String code, String rawResponse) {
        return AdapterResult.builder()
            .status(AcknowledgementStatus.SETTLED)
            .regulatoryReference(regulatoryRef)
            .statusCode(code)
            .statusMessage("Settled by regulatory body")
            .rawResponse(rawResponse)
            .synchronousSettlement(true)
            .build();
    }

    public static AdapterResult rejected(String code, String reason, String rawResponse) {
        return AdapterResult.builder()
            .status(AcknowledgementStatus.REJECTED)
            .statusCode(code)
            .statusMessage(reason)
            .rawResponse(rawResponse)
            .synchronousSettlement(true)
            .build();
    }
}
