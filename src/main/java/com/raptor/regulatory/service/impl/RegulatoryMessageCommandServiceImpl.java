package com.raptor.regulatory.service.impl;

import com.raptor.regulatory.config.RaptorProperties;
import com.raptor.regulatory.domain.enums.MessageDirection;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.domain.model.RaptorIdempotencyRecord;
import com.raptor.regulatory.domain.model.RegulatoryMessage;
import com.raptor.regulatory.dto.request.ExternalBankPaymentRequest;
import com.raptor.regulatory.dto.response.ExternalBankPaymentResponse;
import com.raptor.regulatory.exception.InvalidMessageStateException;
import com.raptor.regulatory.exception.MessageNotFoundException;
import com.raptor.regulatory.kafka.producer.GccForwardProducer;
import com.raptor.regulatory.mapper.RegulatoryMessageMapper;
import com.raptor.regulatory.repository.RaptorIdempotencyRepository;
import com.raptor.regulatory.repository.RegulatoryMessageRepository;
import com.raptor.regulatory.service.RegulatoryMessageCommandService;
import com.raptor.regulatory.util.RaptorReferenceGenerator;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Command service implementation.
 *
 * <p>Handles all state-mutating REST operations:
 * <ul>
 *   <li>Bank payment acceptance (idempotent, with async GCC forward)</li>
 *   <li>Message retry (FAILED/TIMEOUT → RECEIVED_FROM_BANK or RECEIVED_FROM_GCC)</li>
 *   <li>Message cancellation (pre-dispatch stages only)</li>
 * </ul>
 *
 * <p>Transaction strategy:
 * <ul>
 *   <li>{@code acceptBankPayment}  — {@code @Transactional}: atomically persist + idempotency record</li>
 *   <li>{@code retryMessage}       — {@code @Transactional}: reset status + audit log</li>
 *   <li>{@code cancelMessage}      — {@code @Transactional}: state-guard + status update</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RegulatoryMessageCommandServiceImpl implements RegulatoryMessageCommandService {

    private static final List<MessageStatus> CANCELLABLE = List.of(
        MessageStatus.RECEIVED_FROM_BANK,
        MessageStatus.NORMALISING,
        MessageStatus.NORMALISED,
        MessageStatus.RECEIVED_FROM_GCC,
        MessageStatus.PARSING,
        MessageStatus.PARSED,
        MessageStatus.VALIDATING,
        MessageStatus.VALIDATED
    );

    private final RegulatoryMessageRepository messageRepository;
    private final RaptorIdempotencyRepository  idempotencyRepository;
    private final GccForwardProducer           gccForwardProducer;
    private final RegulatoryMessageMapper      mapper;
    private final RaptorReferenceGenerator     referenceGenerator;
    private final RaptorProperties             raptorProperties;
    private final MeterRegistry                meterRegistry;

    // ─────────────────────────────────────────────────────────────────────────
    // Accept bank payment (REST entry point for Bank→GCC flow)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public ExternalBankPaymentResponse acceptBankPayment(ExternalBankPaymentRequest request,
                                                          String idempotencyKey) {
        // ── 1. Idempotency check ──────────────────────────────────────────────
        String idemKey = "BANK-REST-" + idempotencyKey;
        if (idempotencyRepository.existsByIdempotencyKey(idemKey)) {
            RaptorIdempotencyRecord existing =
                idempotencyRepository.findByIdempotencyKey(idemKey).orElseThrow();
            RegulatoryMessage msg = messageRepository
                .findById(existing.getMessageId())
                .orElseThrow(() -> new MessageNotFoundException(existing.getRaptorReference()));
            log.info("Idempotent bank payment replay | idem={} | raptorRef={}",
                idemKey, msg.getRaptorReference());
            meterRegistry.counter("raptor.bank.rest.idempotent").increment();
            return buildBankResponse(msg);
        }

        // ── 2. Resolve regulatory body ────────────────────────────────────────
        RegulatoryBody body = resolveRegulatoryBody(request);

        // ── 3. Map request → domain model ─────────────────────────────────────
        String raptorRef = referenceGenerator.generateInbound(body);
        RegulatoryMessage message = mapper.fromBankRequest(request);
        message.setRaptorReference(raptorRef);
        message.setRegulatoryBody(body);
        message.setIdempotencyKey(idemKey);
        message.setCountryCode(request.getOriginatingCountry().toUpperCase());
        message.setDirection(MessageDirection.BANK_TO_GCC);
        message.setStatus(MessageStatus.RECEIVED_FROM_BANK);

        // ── 4. Persist ────────────────────────────────────────────────────────
        RegulatoryMessage saved = messageRepository.save(message);

        idempotencyRepository.save(RaptorIdempotencyRecord.builder()
            .idempotencyKey(idemKey)
            .messageId(saved.getId())
            .raptorReference(raptorRef)
            .processingStatus("RECEIVED")
            .expiresAt(Instant.now().plusSeconds(
                raptorProperties.getProcessing().getIdempotencyTtlHours() * 3600L))
            .build());

        // ── 5. Forward to GCC asynchronously ─────────────────────────────────
        saved.transitionTo(MessageStatus.NORMALISED, "Normalised from REST request");
        gccForwardProducer.forwardToGcc(saved, buildEventMap(request, raptorRef));
        saved.transitionTo(MessageStatus.FORWARDED_TO_GCC, "Forwarded to GCC");
        messageRepository.save(saved);

        meterRegistry.counter("raptor.bank.rest.accepted",
            "body", body.name()).increment();

        log.info("Bank payment accepted | raptorRef={} | bankMsgId={} | body={} | amount={} {}",
            raptorRef, request.getBankMessageId(), body,
            request.getAmount(), request.getCurrency());

        return buildBankResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Retry
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void retryMessage(String raptorReference, String reason) {
        RegulatoryMessage message = messageRepository
            .findByRaptorReference(raptorReference)
            .orElseThrow(() -> new MessageNotFoundException(raptorReference));

        if (message.getStatus() != MessageStatus.FAILED
                && message.getStatus() != MessageStatus.TIMEOUT) {
            throw new InvalidMessageStateException(
                "Only FAILED or TIMEOUT messages can be retried; current status: "
                    + message.getStatus(), raptorReference);
        }

        log.info("Retrying message | raptorRef={} | retryCount={} | reason={}",
            raptorReference, message.getRetryCount() + 1, reason);

        // Reset to the appropriate initial status based on direction
        MessageStatus resetStatus = message.getDirection() == MessageDirection.BANK_TO_GCC
            ? MessageStatus.RECEIVED_FROM_BANK
            : MessageStatus.RECEIVED_FROM_GCC;

        message.setFailureReason(null);
        message.setAckCode(null);
        message.setAckMessage(null);
        message.incrementRetry();
        message.transitionTo(resetStatus, "Retried: " + reason);
        messageRepository.save(message);

        meterRegistry.counter("raptor.message.retry",
            "body", message.getRegulatoryBody().name()).increment();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Cancel
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void cancelMessage(String raptorReference, String reason) {
        RegulatoryMessage message = messageRepository
            .findByRaptorReference(raptorReference)
            .orElseThrow(() -> new MessageNotFoundException(raptorReference));

        if (!CANCELLABLE.contains(message.getStatus())) {
            throw new InvalidMessageStateException(
                "Cannot cancel message in status: " + message.getStatus()
                    + ". Cancellable statuses: " + CANCELLABLE, raptorReference);
        }

        message.markFailed("Cancelled: " + reason);
        messageRepository.save(message);

        meterRegistry.counter("raptor.message.cancelled",
            "body", message.getRegulatoryBody().name()).increment();

        log.info("Message cancelled | raptorRef={} | reason={}", raptorReference, reason);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private RegulatoryBody resolveRegulatoryBody(ExternalBankPaymentRequest request) {
        if (request.getTargetRegulatoryBody() != null) {
            return request.getTargetRegulatoryBody();
        }
        return switch (request.getOriginatingCountry().toUpperCase()) {
            case "IN" -> RegulatoryBody.RBIIND;
            case "AU" -> RegulatoryBody.NPPAUS;
            case "US" -> RegulatoryBody.FEDWIRE;
            case "GB" -> RegulatoryBody.BACS;
            default   -> throw new IllegalArgumentException(
                "Cannot resolve regulatory body for country: " + request.getOriginatingCountry());
        };
    }

    private ExternalBankPaymentResponse buildBankResponse(RegulatoryMessage message) {
        ExternalBankPaymentResponse response = mapper.toBankResponse(message);
        response.setEstimatedSettlement(settlementEta(message.getRegulatoryBody()));
        return response;
    }

    private String settlementEta(RegulatoryBody body) {
        return switch (body) {
            case NPPAUS  -> "T+0 (NPP real-time, within 30 seconds)";
            case FEDWIRE -> "T+0 (Fedwire same-day)";
            case RBIIND  -> "T+0 to T+1 (NEFT/RTGS/IMPS depending on type)";
            case BACS    -> "T+3 (BACS), T+0 for FPS";
        };
    }

    private Map<String, Object> buildEventMap(ExternalBankPaymentRequest req, String raptorRef) {
        return Map.of(
            "bankMessageId",     req.getBankMessageId(),
            "originatingBank",   nvl(req.getSenderBankCode()),
            "originatingCountry",req.getOriginatingCountry(),
            "amount",            req.getAmount(),
            "currency",          req.getCurrency(),
            "transactionType",   nvl(req.getTransactionType()),
            "senderAccount",     nvl(req.getSenderAccount()),
            "senderBankCode",    nvl(req.getSenderBankCode()),
            "senderName",        nvl(req.getSenderName()),
            "paymentPurpose",    nvl(req.getPaymentPurpose())
        );
    }

    private String nvl(String s) { return s != null ? s : ""; }
}