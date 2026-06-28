package com.raptor.regulatory.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Response returned when an external bank submits a payment to RAPTOR.
 * Carries the RAPTOR reference for tracking the async settlement.
 */
@Data @NoArgsConstructor @AllArgsConstructor @Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Acceptance response for an external bank payment submission")
public class ExternalBankPaymentResponse {

    @Schema(description = "Internal RAPTOR message UUID")
    private UUID id;

    @Schema(description = "RAPTOR tracking reference", example = "RAP-IN-RBIIND-20240628-ABCDE12345")
    private String raptorReference;

    @Schema(description = "Bank's original message ID", example = "HDFC-20240628-TXN001")
    private String bankMessageId;

    @Schema(description = "Current processing status")
    private MessageStatus status;

    @Schema(description = "Resolved regulatory body")
    private RegulatoryBody regulatoryBody;

    @Schema(description = "Human-readable status message")
    private String message;

    private BigDecimal amount;
    private String     currency;

    @Schema(description = "Estimated settlement time description", example = "T+0 (real-time NPP)")
    private String estimatedSettlement;

    private Instant acceptedAt;
}