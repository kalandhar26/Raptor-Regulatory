package com.raptor.regulatory.domain.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Idempotency guard — prevents reprocessing Kafka at-least-once redeliveries.
 */
@Entity
@Table(
    name = "raptor_idempotency_records",
    indexes = {
        @Index(name = "idx_rir_key",     columnList = "idempotency_key", unique = true),
        @Index(name = "idx_rir_expires", columnList = "expires_at")
    }
)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EqualsAndHashCode(of = "id")
public class RaptorIdempotencyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "message_id")
    private UUID messageId;

    @Column(name = "raptor_reference", length = 64)
    private String raptorReference;

    @Column(name = "processing_status", length = 35)
    private String processingStatus;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
