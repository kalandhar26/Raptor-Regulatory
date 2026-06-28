package com.raptor.regulatory.repository;

import com.raptor.regulatory.domain.model.RaptorIdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import java.time.Instant;
import java.util.Optional;
import java.util.UUID;


public interface RaptorIdempotencyRepository extends JpaRepository<RaptorIdempotencyRecord, UUID> {

    Optional<RaptorIdempotencyRecord> findByIdempotencyKey(String idempotencyKey);
    boolean existsByIdempotencyKey(String idempotencyKey);

    @Modifying
    @Query("DELETE FROM RaptorIdempotencyRecord r WHERE r.expiresAt < :now")
    int deleteExpiredRecords(@Param("now") Instant now);
}
