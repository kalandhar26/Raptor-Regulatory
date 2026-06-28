package com.raptor.regulatory.kafka.consumer;

import com.raptor.regulatory.domain.enums.MessageDirection;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.domain.model.RaptorIdempotencyRecord;
import com.raptor.regulatory.domain.model.RegulatoryMessage;
import com.raptor.regulatory.kafka.producer.GccForwardProducer;
import com.raptor.regulatory.repository.RaptorIdempotencyRepository;
import com.raptor.regulatory.repository.RegulatoryMessageRepository;
import com.raptor.regulatory.routing.CountryAdapterRegistry;
import com.raptor.regulatory.util.RaptorReferenceGenerator;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/**
 * Consumes inbound payment messages from external banks on {@code raptor.external.bank.inbound}.
 *
 * <p>This handles the <b>External Bank → GCC</b> flow:
 * <ol>
 *   <li>Parse bank's raw message (may be ISO 20022, SWIFT MT, or proprietary JSON)</li>
 *   <li>Normalise to RAPTOR's internal model</li>
 *   <li>Route to GCC by publishing to the GCC inbound topic</li>
 *   <li>Store the RAPTOR reference for correlating the eventual ACK from GCC</li>
 * </ol>
 *
 * <p>When GCC processes the payment and receives ACK from PLUTUS, it publishes
 * back to {@code gcc.regulatory.ack.inbound}, which RAPTOR relays to the bank.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExternalBankConsumer {

    private final RegulatoryMessageRepository messageRepository;
    private final RaptorIdempotencyRepository idempotencyRepository;
    private final GccForwardProducer          gccForwardProducer;
    private final CountryAdapterRegistry      adapterRegistry;
    private final RaptorReferenceGenerator    referenceGenerator;
    private final MeterRegistry               meterRegistry;

    @KafkaListener(
        topics   = "#{@raptorProperties.kafka.topics.externalBankInbound}",
        groupId  = "raptor-external-bank-group",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @RetryableTopic(
        attempts = "4",
        backoff  = @Backoff(delay = 2000, multiplier = 2),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        dltTopicSuffix = ".dlq", autoCreateTopics = "true"
    )
    @Transactional
    public void onExternalBankMessage(
            ConsumerRecord<String, Map<String, Object>> record,
            Acknowledgment acknowledgment) {

        Map<String, Object> event = record.value();
        String bankMessageId = (String) event.getOrDefault("bankMessageId", "UNKNOWN");

        log.info("External bank message received | bankMsgId={} | origin={} | partition={} | offset={}",
            bankMessageId, event.get("originatingBank"), record.partition(), record.offset());

        meterRegistry.counter("raptor.bank.inbound.received").increment();

        try {
            processExternalBankMessage(event, bankMessageId);
            acknowledgment.acknowledge();
        } catch (Exception ex) {
            log.error("External bank message failed | bankMsgId={} | error={}",
                bankMessageId, ex.getMessage(), ex);
            meterRegistry.counter("raptor.bank.inbound.error").increment();
            throw ex;
        }
    }

    private void processExternalBankMessage(Map<String, Object> event, String bankMessageId) {
        // ── Idempotency ────────────────────────────────────────────────────────
        String idemKey = "BANK-" + bankMessageId;
        if (idempotencyRepository.existsByIdempotencyKey(idemKey)) {
            log.info("Idempotent bank message replay | bankMsgId={}", bankMessageId);
            return;
        }

        // ── Resolve regulatory body from country ───────────────────────────────
        String originatingCountry = (String) event.getOrDefault("originatingCountry", "IN");
        RegulatoryBody body = resolveRegulatoryBody(originatingCountry);

        if (!adapterRegistry.isSupported(body)) {
            log.warn("Unsupported regulatory body for country={} | bankMsgId={}", originatingCountry, bankMessageId);
            return;
        }

        // ── Normalise to RegulatoryMessage ─────────────────────────────────────
        String raptorRef = referenceGenerator.generateInbound(body);
        RegulatoryMessage message = normalise(event, body, raptorRef, originatingCountry);
        message = messageRepository.save(message);

        idempotencyRepository.save(RaptorIdempotencyRecord.builder()
            .idempotencyKey(idemKey)
            .messageId(message.getId())
            .raptorReference(raptorRef)
            .processingStatus("FORWARDING")
            .expiresAt(Instant.now().plusSeconds(86400))
            .build());

        // ── Forward to GCC ─────────────────────────────────────────────────────
        message.transitionTo(MessageStatus.NORMALISED, "Normalised from bank format");
        gccForwardProducer.forwardToGcc(message, event);

        message.transitionTo(MessageStatus.FORWARDED_TO_GCC, "Forwarded to GCC for processing");
        messageRepository.save(message);

        meterRegistry.counter("raptor.bank.forwarded", "body", body.name()).increment();

        log.info("Bank message forwarded to GCC | raptorRef={} | bankMsgId={} | body={}",
            raptorRef, bankMessageId, body);
    }

    private RegulatoryMessage normalise(Map<String, Object> event, RegulatoryBody body,
                                         String raptorRef, String country) {
        return RegulatoryMessage.builder()
            .raptorReference(raptorRef)
            .externalReference((String) event.get("bankMessageId"))
            .idempotencyKey("BANK-" + event.get("bankMessageId"))
            .direction(MessageDirection.BANK_TO_GCC)
            .status(MessageStatus.RECEIVED_FROM_BANK)
            .regulatoryBody(body)
            .countryCode(country)
            .amount(event.get("amount") instanceof Number n
                ? new java.math.BigDecimal(n.toString()) : null)
            .currency((String) event.getOrDefault("currency", "USD"))
            .transactionType((String) event.getOrDefault("transactionType", "CREDIT_TRANSFER"))
            .senderAccount((String) event.getOrDefault("senderAccount", ""))
            .senderBankCode((String) event.getOrDefault("senderBankCode", ""))
            .senderName((String) event.getOrDefault("senderName", ""))
            .senderCountry(country)
            .receiverAccount((String) event.getOrDefault("receiverAccount", ""))
            .receiverBankCode((String) event.getOrDefault("receiverBankCode", ""))
            .receiverName((String) event.getOrDefault("receiverName", ""))
            .receiverCountry((String) event.getOrDefault("receiverCountry", country))
            .rawInboundPayload(event.toString())
            .paymentPurpose((String) event.get("paymentPurpose"))
            .priority((String) event.getOrDefault("priority", "NORMAL"))
            .build();
    }

    private RegulatoryBody resolveRegulatoryBody(String country) {
        return switch (country.toUpperCase()) {
            case "IN"  -> RegulatoryBody.RBIIND;
            case "AU"  -> RegulatoryBody.NPPAUS;
            case "US"  -> RegulatoryBody.FEDWIRE;
            case "GB"  -> RegulatoryBody.BACS;
            default    -> RegulatoryBody.RBIIND;
        };
    }
}
