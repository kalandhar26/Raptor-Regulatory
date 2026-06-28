package com.raptor.regulatory.domain.model;

import com.raptor.regulatory.domain.enums.MessageStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable audit entry for every RegulatoryMessage state transition.
 */
@Entity
@Table(
    name = "message_audit_logs",
    indexes = {
        @Index(name = "idx_mal_message_id",  columnList = "regulatory_message_id"),
        @Index(name = "idx_mal_occurred_at", columnList = "occurred_at")
    }
)
@Getter @NoArgsConstructor @AllArgsConstructor @Builder
@EqualsAndHashCode(of = "id")
public class MessageAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "regulatory_message_id", nullable = false, updatable = false)
    private RegulatoryMessage regulatoryMessage;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 35)
    private MessageStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 35)
    private MessageStatus newStatus;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "actor", length = 100)
    @Builder.Default
    private String actor = "RAPTOR_SYSTEM";

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
