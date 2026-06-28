package com.raptor.regulatory.processor;

import com.raptor.regulatory.adapter.AdapterException;
import com.raptor.regulatory.adapter.AdapterResult;
import com.raptor.regulatory.adapter.CountryAdapter;
import com.raptor.regulatory.config.RaptorProperties;
import com.raptor.regulatory.domain.enums.MessageDirection;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.domain.event.GccDispatchedEvent;
import com.raptor.regulatory.domain.model.RaptorIdempotencyRecord;
import com.raptor.regulatory.domain.model.RegulatoryMessage;
import com.raptor.regulatory.kafka.producer.GccAckProducer;
import com.raptor.regulatory.repository.RaptorIdempotencyRepository;
import com.raptor.regulatory.repository.RegulatoryMessageRepository;
import com.raptor.regulatory.routing.CountryAdapterRegistry;
import com.raptor.regulatory.util.RaptorReferenceGenerator;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Core message processing pipeline for the GCC→Regulatory flow.
 *
 * <p>Called by all four country Kafka consumers after a message arrives
 * on its country-specific topic. Executes the pipeline:
 * <pre>
 * 1. Idempotency check
 * 2. Persist as RegulatoryMessage
 * 3. Parse wire payload (adapter)
 * 4. Validate country-specific rules (adapter)
 * 5. Submit to regulatory body (adapter)
 * 6. Publish ACK back to GCC
 * </pre>
 *
 * <p>Each step is transactional at the persistence level. The ACK publish
 * happens after the transaction commits to avoid orphaned Kafka messages.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RegulatoryMessageProcessor {

    private final CountryAdapterRegistry      adapterRegistry;
    private final RegulatoryMessageRepository messageRepository;
    private final RaptorIdempotencyRepository idempotencyRepository;
    private final GccAckProducer              gccAckProducer;
    private final RaptorReferenceGenerator    referenceGenerator;
    private final RaptorProperties            raptorProperties;
    private final MeterRegistry               meterRegistry;

    /**
     * Full processing pipeline for a message arriving from GCC.
     *
     * @param event  the deserialized Kafka event from GCC
     * @param body   the regulatory body (determines adapter selection)
     */
    @Transactional
    public void process(GccDispatchedEvent event, RegulatoryBody body) {
        String idempotencyKey = buildIdempotencyKey(event, body);
        Timer.Sample timer = Timer.start(meterRegistry);

        // ── 1. Idempotency check ─────────────────────────────────────────────
        if (idempotencyRepository.existsByIdempotencyKey(idempotencyKey)) {
            log.info("Idempotent replay | idem={} | gccRef={}", idempotencyKey, event.getGccReference());
            meterRegistry.counter("raptor.idempotent.replay", "body", body.name()).increment();
            return;
        }

        // ── 2. Persist ────────────────────────────────────────────────────────
        String raptorRef = referenceGenerator.generateOutbound(body);
        RegulatoryMessage message = buildMessage(event, body, raptorRef);
        message = messageRepository.save(message);

        saveIdempotencyRecord(idempotencyKey, message);

        log.info("Processing message | raptorRef={} | gccRef={} | body={} | country={}",
            raptorRef, event.getGccReference(), body, message.getCountryCode());

        // ── 3-5. Adapter pipeline ──────────────────────────────────────────────
        CountryAdapter adapter = adapterRegistry.getAdapter(body);
        AdapterResult result;

        try {
            // Parse
            message.transitionTo(MessageStatus.PARSING, "Parsing " + message.getMessageFormat());
            adapter.parsePayload(message);
            message.transitionTo(MessageStatus.PARSED, "Payload parsed successfully");
            messageRepository.save(message);

            // Validate
            message.transitionTo(MessageStatus.VALIDATING, "Country-specific validation");
            adapter.validate(message);
            message.transitionTo(MessageStatus.VALIDATED, "Validation passed");
            messageRepository.save(message);

            // Submit
            message.transitionTo(MessageStatus.PROCESSING,
                "Submitting to " + body.name() + " regulatory system");
            result = adapter.submit(message);
            messageRepository.save(message);

        } catch (AdapterException ex) {
            log.error("Adapter failure | raptorRef={} | stage={} | error={}",
                raptorRef, ex.getStage(), ex.getMessage());
            message.markFailed("Adapter [" + ex.getStage() + "]: " + ex.getMessage());
            messageRepository.save(message);
            gccAckProducer.publishErrorAckToGcc(message, "ADAPTER_" + ex.getStage() + "_FAIL", ex.getMessage());
            meterRegistry.counter("raptor.processing.failure",
                "body", body.name(), "stage", ex.getStage()).increment();
            return;
        } catch (Exception ex) {
            log.error("Unexpected processing error | raptorRef={} | error={}", raptorRef, ex.getMessage(), ex);
            message.markFailed("Unexpected error: " + ex.getMessage());
            messageRepository.save(message);
            gccAckProducer.publishErrorAckToGcc(message, "INTERNAL_ERROR", ex.getMessage());
            meterRegistry.counter("raptor.processing.error", "body", body.name()).increment();
            return;
        }

        // ── 6. Apply result and publish ACK ────────────────────────────────────
        applyAdapterResult(message, result);
        messageRepository.save(message);

        // ACK published after DB commit
        gccAckProducer.publishAckToGcc(message, result);

        timer.stop(Timer.builder("raptor.processing.latency")
            .tag("body",   body.name())
            .tag("status", result.getStatus().name())
            .register(meterRegistry));

        meterRegistry.counter("raptor.processing.success",
            "body",   body.name(),
            "status", result.getStatus().name()).increment();

        log.info("Message processed | raptorRef={} | status={} | regulatoryRef={}",
            raptorRef, result.getStatus(), result.getRegulatoryReference());
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void applyAdapterResult(RegulatoryMessage message, AdapterResult result) {
        message.setExternalReference(result.getRegulatoryReference());
        message.markAckSentToGcc(result.getStatus(), result.getStatusCode(), result.getStatusMessage());

        MessageStatus nextStatus = switch (result.getStatus()) {
            case SETTLED   -> MessageStatus.SETTLED;
            case ACCEPTED,
                 PROCESSING -> MessageStatus.SUBMITTED;
            case REJECTED  -> MessageStatus.REJECTED_BY_REGULATORY;
            case RETURNED  -> MessageStatus.RETURNED;
            default         -> MessageStatus.FAILED;
        };

        if (nextStatus == MessageStatus.SETTLED) {
            message.markSettled(result.getRegulatoryReference(), result.getStatusCode());
        } else if (nextStatus == MessageStatus.REJECTED_BY_REGULATORY) {
            message.markRejected(result.getStatusMessage(), result.getStatusCode());
        } else {
            message.transitionTo(nextStatus, result.getStatusMessage());
        }
    }

    private RegulatoryMessage buildMessage(GccDispatchedEvent event,
                                           RegulatoryBody body, String raptorRef) {
        String countryCode = resolveCountry(body);
        return RegulatoryMessage.builder()
            .raptorReference(raptorRef)
            .gccReference(event.getGccReference())
            .plutusReference(event.getPlutusReference())
            .idempotencyKey(buildIdempotencyKey(event, body))
            .direction(MessageDirection.GCC_TO_REGULATORY)
            .status(MessageStatus.RECEIVED_FROM_GCC)
            .regulatoryBody(body)
            .countryCode(countryCode)
            .messageFormat(com.raptor.regulatory.domain.enums.MessageFormat.valueOf(
                event.getMessageFormat() != null ? event.getMessageFormat() : "ISO20022_XML"))
            .amount(event.getAmount())
            .currency(event.getCurrency())
            .transactionType(event.getTransactionType())
            .senderAccount(event.getSenderAccount())
            .senderBankCode(event.getSenderBankCode())
            .senderBic(event.getSenderBic())
            .senderName(event.getSenderName())
            .senderCountry(event.getSenderCountry())
            .senderIfsc(event.getSenderIfsc())
            .receiverAccount(event.getReceiverAccount())
            .receiverBankCode(event.getReceiverBankCode())
            .receiverBic(event.getReceiverBic())
            .receiverName(event.getReceiverName())
            .receiverCountry(event.getReceiverCountry())
            .receiverIfsc(event.getReceiverIfsc())
            .rawInboundPayload(event.getRawPayload())
            .paymentPurpose(event.getPaymentPurpose())
            .remittanceInfo(event.getRemittanceInfo())
            .priority(event.getPriority())
            .build();
    }

    private void saveIdempotencyRecord(String key, RegulatoryMessage message) {
        idempotencyRepository.save(RaptorIdempotencyRecord.builder()
            .idempotencyKey(key)
            .messageId(message.getId())
            .raptorReference(message.getRaptorReference())
            .processingStatus("RECEIVED")
            .expiresAt(Instant.now().plusSeconds(
                raptorProperties.getProcessing().getIdempotencyTtlHours() * 3600L))
            .build());
    }

    private String buildIdempotencyKey(GccDispatchedEvent event, RegulatoryBody body) {
        String base = event.getIdempotencyKey() != null
            ? event.getIdempotencyKey()
            : event.getGccReference();
        return base + "-" + body.name();
    }

    private String resolveCountry(RegulatoryBody body) {
        return switch (body) {
            case RBIIND  -> "IN";
            case NPPAUS  -> "AU";
            case FEDWIRE -> "US";
            case BACS    -> "GB";
        };
    }
}
