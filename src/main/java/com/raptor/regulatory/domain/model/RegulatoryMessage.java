package com.raptor.regulatory.domain.model;

import com.raptor.regulatory.domain.enums.*;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * RegulatoryMessage — RAPTOR's core aggregate root.
 *
 * <p>Represents a payment message flowing through RAPTOR in either direction:
 * <ul>
 *   <li><b>GCC_TO_REGULATORY:</b> GCC dispatches a transformed payment to RAPTOR;
 *       RAPTOR processes it through the country adapter and returns an ACK to GCC.</li>
 *   <li><b>BANK_TO_GCC:</b> An external bank sends a payment to RAPTOR; RAPTOR
 *       normalises it and forwards to GCC, then relays the GCC ACK back to the bank.</li>
 * </ul>
 *
 * <p>Each message is scoped to exactly one country ({@link RegulatoryBody}) and
 * is processed by the corresponding country adapter.
 */
@Entity
@Table(
    name = "regulatory_messages",
    indexes = {
        @Index(name = "idx_rm_raptor_ref",   columnList = "raptor_reference",   unique = true),
        @Index(name = "idx_rm_gcc_ref",       columnList = "gcc_reference"),
        @Index(name = "idx_rm_external_ref",  columnList = "external_reference"),
        @Index(name = "idx_rm_status",        columnList = "status"),
        @Index(name = "idx_rm_direction",     columnList = "direction"),
        @Index(name = "idx_rm_reg_body",      columnList = "regulatory_body"),
        @Index(name = "idx_rm_country",       columnList = "country_code"),
        @Index(name = "idx_rm_created_at",    columnList = "created_at"),
        @Index(name = "idx_rm_idempotency",   columnList = "idempotency_key",   unique = true)
    }
)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@ToString(exclude = "auditLogs")
@EqualsAndHashCode(of = "id")
public class RegulatoryMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /** RAPTOR-generated reference (RAP-IN-YYYYMMDD-XXXXXXXXXX or RAP-OUT-…). */
    @Column(name = "raptor_reference", nullable = false, unique = true, length = 64)
    private String raptorReference;

    /** GCC reference from GCC system (present for GCC→Regulatory flow). */
    @Column(name = "gcc_reference", length = 64)
    private String gccReference;

    /** PLUTUS transaction reference (end-to-end). */
    @Column(name = "plutus_reference", length = 64)
    private String plutusReference;

    /**
     * Reference assigned by the actual regulatory body or external bank.
     * For RBI: UTR number. For NPP: EndToEndId. For FEDWIRE: IMAD. For BACS: sort+account.
     */
    @Column(name = "external_reference", length = 64)
    private String externalReference;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 30)
    private MessageDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private MessageStatus status = MessageStatus.RECEIVED_FROM_GCC;

    @Enumerated(EnumType.STRING)
    @Column(name = "regulatory_body", nullable = false, length = 20)
    private RegulatoryBody regulatoryBody;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_format", length = 20)
    private MessageFormat messageFormat;

    /** ISO 3166-1 alpha-2 country code (IN, AU, US, GB). */
    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    // ── Financial ─────────────────────────────────────────────────────────────
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "transaction_type", length = 20)
    private String transactionType;

    // ── Sender ────────────────────────────────────────────────────────────────
    @Column(name = "sender_account", nullable = false, length = 34)
    private String senderAccount;

    @Column(name = "sender_bank_code", nullable = false, length = 20)
    private String senderBankCode;

    @Column(name = "sender_bic", length = 11)
    private String senderBic;

    @Column(name = "sender_name", nullable = false, length = 100)
    private String senderName;

    @Column(name = "sender_country", nullable = false, length = 2)
    private String senderCountry;

    @Column(name = "sender_ifsc", length = 11)
    private String senderIfsc;

    // ── Receiver ──────────────────────────────────────────────────────────────
    @Column(name = "receiver_account", nullable = false, length = 34)
    private String receiverAccount;

    @Column(name = "receiver_bank_code", nullable = false, length = 20)
    private String receiverBankCode;

    @Column(name = "receiver_bic", length = 11)
    private String receiverBic;

    @Column(name = "receiver_name", nullable = false, length = 100)
    private String receiverName;

    @Column(name = "receiver_country", nullable = false, length = 2)
    private String receiverCountry;

    @Column(name = "receiver_ifsc", length = 11)
    private String receiverIfsc;

    // ── Payloads ──────────────────────────────────────────────────────────────
    /** Raw inbound payload (XML, STD18, JSON) from GCC or external bank. */
    @Column(name = "raw_inbound_payload", columnDefinition = "TEXT")
    private String rawInboundPayload;

    /** Parsed and normalised JSON representation of the message. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "normalised_payload", columnDefinition = "jsonb")
    private String normalisedPayload;

    // ── ACK tracking ─────────────────────────────────────────────────────────
    @Enumerated(EnumType.STRING)
    @Column(name = "ack_status", length = 20)
    private AcknowledgementStatus ackStatus;

    @Column(name = "ack_code", length = 20)
    private String ackCode;

    @Column(name = "ack_message", length = 500)
    private String ackMessage;

    @Column(name = "ack_sent_at")
    private Instant ackSentAt;

    @Column(name = "regulatory_settled_at")
    private Instant regulatorySettledAt;

    // ── Metadata ──────────────────────────────────────────────────────────────
    @Column(name = "payment_purpose", length = 140)
    private String paymentPurpose;

    @Column(name = "remittance_info", length = 140)
    private String remittanceInfo;

    @Column(name = "priority", length = 10)
    @Builder.Default
    private String priority = "NORMAL";

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "retry_count")
    @Builder.Default
    private int retryCount = 0;

    @Version
    @Column(name = "version")
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @OneToMany(mappedBy = "regulatoryMessage", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<MessageAuditLog> auditLogs = new ArrayList<>();

    // ── Domain Behaviour ──────────────────────────────────────────────────────

    public void transitionTo(MessageStatus newStatus, String reason) {
        MessageStatus prev = this.status;
        this.status = newStatus;
        auditLogs.add(MessageAuditLog.builder()
            .regulatoryMessage(this)
            .previousStatus(prev)
            .newStatus(newStatus)
            .reason(reason)
            .occurredAt(Instant.now())
            .build());
        if (isTerminal(newStatus)) this.completedAt = Instant.now();
    }

    public void markSettled(String regulatoryRef, String ackCode) {
        this.externalReference    = regulatoryRef;
        this.ackCode              = ackCode;
        this.ackStatus            = AcknowledgementStatus.SETTLED;
        this.regulatorySettledAt  = Instant.now();
        transitionTo(MessageStatus.SETTLED, "Settled by regulatory body | ref=" + regulatoryRef);
    }

    public void markRejected(String reason, String code) {
        this.ackStatus    = AcknowledgementStatus.REJECTED;
        this.ackCode      = code;
        this.ackMessage   = reason;
        this.failureReason = reason;
        transitionTo(MessageStatus.REJECTED_BY_REGULATORY, reason);
    }

    public void markFailed(String reason) {
        this.failureReason = reason;
        transitionTo(MessageStatus.FAILED, reason);
    }

    public void markAckSentToGcc(AcknowledgementStatus status, String code, String message) {
        this.ackStatus  = status;
        this.ackCode    = code;
        this.ackMessage = message;
        this.ackSentAt  = Instant.now();
    }

    public void incrementRetry() { this.retryCount++; }

    public boolean isTerminal() { return isTerminal(this.status); }

    private boolean isTerminal(MessageStatus s) {
        return s == MessageStatus.SETTLED
            || s == MessageStatus.FAILED
            || s == MessageStatus.COMPENSATED
            || s == MessageStatus.REJECTED_BY_REGULATORY
            || s == MessageStatus.TIMEOUT
            || s == MessageStatus.GCC_ACK_RECEIVED;
    }
}
