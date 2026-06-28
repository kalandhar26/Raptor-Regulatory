package com.raptor.regulatory.repository;

import com.raptor.regulatory.domain.enums.MessageDirection;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.domain.model.RegulatoryMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface RegulatoryMessageRepository extends JpaRepository<RegulatoryMessage, UUID> {

    Optional<RegulatoryMessage> findByRaptorReference(String raptorReference);
    Optional<RegulatoryMessage> findByGccReference(String gccReference);
    Optional<RegulatoryMessage> findByExternalReference(String externalReference);
    Optional<RegulatoryMessage> findByIdempotencyKey(String idempotencyKey);
    boolean existsByIdempotencyKey(String idempotencyKey);

    Page<RegulatoryMessage> findByStatus(MessageStatus status, Pageable pageable);
    Page<RegulatoryMessage> findByRegulatoryBody(RegulatoryBody body, Pageable pageable);
    Page<RegulatoryMessage> findByCountryCode(String countryCode, Pageable pageable);
    Page<RegulatoryMessage> findByDirection(MessageDirection direction, Pageable pageable);

    @Query("""
        SELECT m FROM RegulatoryMessage m
        WHERE m.status = :status
        AND m.createdAt < :cutoff
        ORDER BY m.createdAt ASC
        """)
    List<RegulatoryMessage> findStaleMessages(
        @Param("status") MessageStatus status,
        @Param("cutoff") Instant cutoff,
        Pageable pageable
    );

    @Query("""
        SELECT COUNT(m) FROM RegulatoryMessage m
        WHERE m.regulatoryBody = :body
        AND m.status = :status
        AND m.createdAt >= :from
        """)
    long countByBodyAndStatusSince(
        @Param("body")   RegulatoryBody body,
        @Param("status") MessageStatus status,
        @Param("from")   Instant from
    );

    @Modifying
    @Query("""
        UPDATE RegulatoryMessage m
        SET m.status = :newStatus, m.updatedAt = :now
        WHERE m.id = :id AND m.status = :expectedStatus
        """)
    int compareAndSetStatus(@Param("id") UUID id,
                            @Param("expectedStatus") MessageStatus expected,
                            @Param("newStatus")      MessageStatus newStatus,
                            @Param("now")            Instant now);
}
