package com.raptor.regulatory.service;

import com.raptor.regulatory.domain.enums.MessageDirection;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.dto.response.CountryStatsResponse;
import com.raptor.regulatory.dto.response.MessageStatusResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Query side of CQRS — all read-only operations on regulatory messages.
 * All implementations are {@code @Transactional(readOnly = true)}.
 */
public interface RegulatoryMessageQueryService {

    MessageStatusResponse getByRaptorReference(String raptorReference);

    MessageStatusResponse getByGccReference(String gccReference);

    MessageStatusResponse getByExternalReference(String externalReference);

    MessageStatusResponse getById(UUID id);

    Page<MessageStatusResponse> getByStatus(MessageStatus status, Pageable pageable);

    Page<MessageStatusResponse> getByRegulatoryBody(RegulatoryBody body, Pageable pageable);

    Page<MessageStatusResponse> getByCountryCode(String countryCode, Pageable pageable);

    Page<MessageStatusResponse> getByDirection(MessageDirection direction, Pageable pageable);

    /**
     * Returns per-country throughput stats for the last 24 hours.
     */
    CountryStatsResponse getStats();
}