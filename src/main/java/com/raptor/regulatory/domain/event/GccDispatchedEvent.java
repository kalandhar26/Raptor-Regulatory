package com.raptor.regulatory.domain.event;

import lombok.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Message dispatched by GCC to a RAPTOR country-specific queue.
 *
 * <p>GCC publishes to one of:
 * <ul>
 *   <li>{@code gcc.regulatory.rbi.outbound}    — India (RBIIND)</li>
 *   <li>{@code gcc.regulatory.npp.outbound}    — Australia (NPPAUS)</li>
 *   <li>{@code gcc.regulatory.fedwire.outbound} — USA (FEDWIRE)</li>
 *   <li>{@code gcc.regulatory.bacs.outbound}   — UK (BACS)</li>
 * </ul>
 *
 * <p>The {@code rawPayload} carries the wire-format string (ISO 20022 XML,
 * FEDWIRE XML, or BACS STD18) produced by GCC's transformation layer.
 * RAPTOR country adapters parse this to extract normalised fields.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GccDispatchedEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    // ── Identifiers ───────────────────────────────────────────────────────────
    private String    gccReference;
    private String    plutusReference;
    private String    idempotencyKey;
    private String    correlationId;

    // ── Routing ───────────────────────────────────────────────────────────────
    /** Target regulatory body name: "RBIIND", "NPPAUS", "FEDWIRE", "BACS". */
    private String    targetRegulatoryBody;

    /** Wire-format name: "ISO20022_XML", "FEDWIRE_XML", "BACS_STD18". */
    private String    messageFormat;

    /** The raw transformed payload (XML or fixed-width). Parsed by the country adapter. */
    private String    rawPayload;

    // ── Financial ─────────────────────────────────────────────────────────────
    private BigDecimal amount;
    private String     currency;
    private String     transactionType;

    // ── Sender ────────────────────────────────────────────────────────────────
    private String senderAccount;
    private String senderBankCode;
    private String senderBic;
    private String senderName;
    private String senderCountry;
    private String senderIfsc;

    // ── Receiver ──────────────────────────────────────────────────────────────
    private String receiverAccount;
    private String receiverBankCode;
    private String receiverBic;
    private String receiverName;
    private String receiverCountry;
    private String receiverIfsc;

    // ── Metadata ──────────────────────────────────────────────────────────────
    private String  paymentPurpose;
    private String  remittanceInfo;
    private String  priority;
    private Instant dispatchedAt;
}
