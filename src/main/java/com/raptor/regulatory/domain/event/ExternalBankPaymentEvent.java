package com.raptor.regulatory.domain.event;

import com.raptor.regulatory.domain.enums.RegulatoryBody;
import lombok.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Payment message received from an external bank on {@code raptor.external.bank.inbound}.
 *
 * <p>RAPTOR normalises this into a {@link com.raptor.regulatory.domain.model.RegulatoryMessage}
 * and forwards it to GCC for full clearing and settlement processing.</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExternalBankPaymentEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    private UUID           eventId;

    /** Reference number assigned by the originating bank. */
    private String         bankMessageId;

    /** BIC of the originating bank. */
    private String         originatingBank;

    /** ISO 3166-1 alpha-2 country of the originating bank. */
    private String         originatingCountry;

    /** Resolved by RAPTOR from country code. */
    private RegulatoryBody targetRegulatoryBody;

    /** Format the bank used: "ISO20022_XML", "SWIFT_MT", "JSON". */
    private String         messageFormat;

    /** Raw inbound payload from the bank. */
    private String         rawPayload;

    // ── Financial ─────────────────────────────────────────────────────────────
    private BigDecimal amount;
    private String     currency;
    private String     transactionType;

    // ── Parties ───────────────────────────────────────────────────────────────
    private String senderAccount;
    private String senderBankCode;
    private String senderName;
    private String senderCountry;
    private String receiverAccount;
    private String receiverBankCode;
    private String receiverName;
    private String receiverCountry;

    // ── Metadata ──────────────────────────────────────────────────────────────
    private String  paymentPurpose;
    private String  remittanceInfo;
    private String  priority;
    private Instant receivedAt;
}
