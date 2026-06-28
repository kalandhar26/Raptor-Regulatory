package com.raptor.regulatory.dto.request;

import com.raptor.regulatory.domain.enums.RegulatoryBody;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;

/**
 * REST request DTO for an external bank submitting a payment to RAPTOR.
 *
 * <p>This is the HTTP entry point for the Bank → GCC flow. Banks that do not
 * use Kafka can POST here directly; RAPTOR normalises and forwards to GCC.
 */
@Data @NoArgsConstructor @AllArgsConstructor @Builder
@Schema(description = "Inbound payment from an external bank")
public class ExternalBankPaymentRequest {

    @NotBlank
    @Schema(description = "Bank's own message reference", example = "HDFC-20240628-TXN001")
    private String bankMessageId;

    @NotBlank
    @Schema(description = "BIC of the originating bank", example = "HDFCINBB")
    private String originatingBank;

    @NotBlank @Size(min = 2, max = 2)
    @Schema(description = "ISO 3166-1 alpha-2 country of the originating bank", example = "IN")
    private String originatingCountry;

    @Schema(description = "Target regulatory body — inferred from country if not provided")
    private RegulatoryBody targetRegulatoryBody;

    @NotNull @Positive
    @DecimalMax("999999999.9999")
    @Schema(description = "Transaction amount", example = "75000.00")
    private BigDecimal amount;

    @NotBlank @Size(min = 3, max = 3)
    @Schema(description = "ISO 4217 currency code", example = "INR")
    private String currency;

    @NotBlank
    @Schema(description = "Transaction type", example = "NEFT")
    private String transactionType;

    // ── Sender ────────────────────────────────────────────────────────────────
    @NotBlank private String senderAccount;
    @NotBlank private String senderBankCode;
    private String           senderIfsc;
    @NotBlank private String senderName;
    @NotBlank @Size(min = 2, max = 2) private String senderCountry;

    // ── Receiver ──────────────────────────────────────────────────────────────
    @NotBlank private String receiverAccount;
    @NotBlank private String receiverBankCode;
    private String           receiverIfsc;
    @NotBlank private String receiverName;
    @NotBlank @Size(min = 2, max = 2) private String receiverCountry;

    // ── Metadata ──────────────────────────────────────────────────────────────
    @Size(max = 140) private String paymentPurpose;
    @Size(max = 140) private String remittanceInfo;
    @Pattern(regexp = "^(NORMAL|HIGH|URGENT)$")
    @Builder.Default private String priority = "NORMAL";

    /** Raw payload from the bank (ISO 20022 XML, SWIFT MT, etc.) — optional. */
    private String rawPayload;
}