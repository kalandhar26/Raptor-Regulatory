package com.raptor.regulatory.service.impl;

import com.raptor.regulatory.domain.enums.MessageDirection;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.dto.response.CountryStatsResponse;
import com.raptor.regulatory.dto.response.MessageStatusResponse;
import com.raptor.regulatory.exception.MessageNotFoundException;
import com.raptor.regulatory.mapper.RegulatoryMessageMapper;
import com.raptor.regulatory.repository.RegulatoryMessageRepository;
import com.raptor.regulatory.service.RegulatoryMessageQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only query service for regulatory messages.
 *
 * <p>All methods are {@code @Transactional(readOnly = true)} to enable
 * read-replica routing and skip dirty checking in Hibernate.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegulatoryMessageQueryServiceImpl implements RegulatoryMessageQueryService {

    private final RegulatoryMessageRepository messageRepository;
    private final RegulatoryMessageMapper      mapper;

    @Override
    public MessageStatusResponse getByRaptorReference(String raptorReference) {
        log.debug("Query by raptorRef={}", raptorReference);
        return messageRepository.findByRaptorReference(raptorReference)
            .map(mapper::toStatusResponse)
            .orElseThrow(() -> new MessageNotFoundException(raptorReference));
    }

    @Override
    public MessageStatusResponse getByGccReference(String gccReference) {
        log.debug("Query by gccRef={}", gccReference);
        return messageRepository.findByGccReference(gccReference)
            .map(mapper::toStatusResponse)
            .orElseThrow(() -> new MessageNotFoundException("GCC:" + gccReference));
    }

    @Override
    public MessageStatusResponse getByExternalReference(String externalReference) {
        log.debug("Query by externalRef={}", externalReference);
        return messageRepository.findByExternalReference(externalReference)
            .map(mapper::toStatusResponse)
            .orElseThrow(() -> new MessageNotFoundException("EXT:" + externalReference));
    }

    @Override
    public MessageStatusResponse getById(UUID id) {
        log.debug("Query by id={}", id);
        return messageRepository.findById(id)
            .map(mapper::toStatusResponse)
            .orElseThrow(() -> new MessageNotFoundException(id.toString()));
    }

    @Override
    public Page<MessageStatusResponse> getByStatus(MessageStatus status, Pageable pageable) {
        log.debug("Query by status={}", status);
        return messageRepository.findByStatus(status, pageable)
            .map(mapper::toStatusResponse);
    }

    @Override
    public Page<MessageStatusResponse> getByRegulatoryBody(RegulatoryBody body, Pageable pageable) {
        log.debug("Query by regulatoryBody={}", body);
        return messageRepository.findByRegulatoryBody(body, pageable)
            .map(mapper::toStatusResponse);
    }

    @Override
    public Page<MessageStatusResponse> getByCountryCode(String countryCode, Pageable pageable) {
        log.debug("Query by countryCode={}", countryCode);
        return messageRepository.findByCountryCode(countryCode.toUpperCase(), pageable)
            .map(mapper::toStatusResponse);
    }

    @Override
    public Page<MessageStatusResponse> getByDirection(MessageDirection direction, Pageable pageable) {
        log.debug("Query by direction={}", direction);
        return messageRepository.findByDirection(direction, pageable)
            .map(mapper::toStatusResponse);
    }

    @Override
    public CountryStatsResponse getStats() {
        Instant now  = Instant.now();
        Instant from = now.minusSeconds(86400); // last 24h

        Map<String, CountryStatsResponse.BodyStats> stats = new HashMap<>();

        Map<RegulatoryBody, String> countryCodes = Map.of(
            RegulatoryBody.RBIIND,  "IN",
            RegulatoryBody.NPPAUS,  "AU",
            RegulatoryBody.FEDWIRE, "US",
            RegulatoryBody.BACS,    "GB"
        );

        for (RegulatoryBody body : RegulatoryBody.values()) {
            long settled  = messageRepository.countByBodyAndStatusSince(body, MessageStatus.SETTLED,  from);
            long failed   = messageRepository.countByBodyAndStatusSince(body, MessageStatus.FAILED,   from);
            long received = messageRepository.countByBodyAndStatusSince(body, MessageStatus.RECEIVED_FROM_GCC, from)
                          + messageRepository.countByBodyAndStatusSince(body, MessageStatus.RECEIVED_FROM_BANK, from);
            long rejected = messageRepository.countByBodyAndStatusSince(body, MessageStatus.REJECTED_BY_REGULATORY, from);

            stats.put(body.name(), CountryStatsResponse.BodyStats.builder()
                .regulatoryBody(body.name())
                .countryCode(countryCodes.getOrDefault(body, "??"))
                .received(received)
                .settled(settled)
                .failed(failed)
                .rejected(rejected)
                .pending(received - settled - failed - rejected)
                .build());
        }

        return CountryStatsResponse.builder()
            .reportedAt(now)
            .windowDescription("Last 24 hours")
            .stats(stats)
            .build();
    }
}