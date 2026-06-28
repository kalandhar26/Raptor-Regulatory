package com.raptor.regulatory.kafka.producer;

import com.raptor.regulatory.domain.model.RegulatoryMessage;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Publishes normalised external bank messages to GCC's inbound topic
 * ({@code plutus.gcc.outbound}) for full clearing processing.
 *
 * <p>GCC receives this, enriches and transforms it, then routes to PLUTUS.
 * PLUTUS processes the payment and sends an ACK back via GCC → RAPTOR.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GccForwardProducer {

    /** GCC's inbound topic from PLUTUS — we reuse this as the entry point. */
    private static final String GCC_INBOUND_TOPIC = "plutus.gcc.outbound";

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final MeterRegistry                 meterRegistry;

    public void forwardToGcc(RegulatoryMessage message, Map<String, Object> originalEvent) {
        Map<String, Object> gccPayload = buildGccPayload(message, originalEvent);
        String key = message.getRaptorReference();

        ProducerRecord<String, Object> record =
            new ProducerRecord<>(GCC_INBOUND_TOPIC, key, gccPayload);

        record.headers()
            .add(header("sourceSystem",      "RAPTOR"))
            .add(header("eventType",         "BANK_TO_GCC_FORWARD"))
            .add(header("raptorReference",   message.getRaptorReference()))
            .add(header("externalReference", nvl(message.getExternalReference())))
            .add(header("regulatoryBody",    message.getRegulatoryBody().name()))
            .add(header("countryCode",       message.getCountryCode()))
            .add(header("timestamp",         Instant.now().toString()));

        kafkaTemplate.send(record).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to forward bank message to GCC | raptorRef={} | error={}",
                    message.getRaptorReference(), ex.getMessage());
                meterRegistry.counter("raptor.gcc.forward.failure").increment();
            } else {
                log.info("Bank message forwarded to GCC | raptorRef={} | topic={} | partition={} | offset={}",
                    message.getRaptorReference(), GCC_INBOUND_TOPIC,
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset());
                meterRegistry.counter("raptor.gcc.forward.success",
                    "body", message.getRegulatoryBody().name()).increment();
            }
        });
    }

    private Map<String, Object> buildGccPayload(RegulatoryMessage msg,
                                                 Map<String, Object> original) {
        Map<String, Object> payload = new HashMap<>();
        // Required GCC contract fields
        payload.put("transactionReference",  msg.getRaptorReference());
        payload.put("transactionId",         msg.getId().toString());
        payload.put("idempotencyKey",        "RAPTOR-FWD-" + msg.getRaptorReference());
        payload.put("sourceSystem",          "RAPTOR");
        payload.put("targetRegulatoryBody",  msg.getRegulatoryBody().name());
        payload.put("priority",              nvl(msg.getPriority()));
        payload.put("correlationId",         UUID.randomUUID().toString());
        payload.put("schemaVersion",         "v1");
        payload.put("timestamp",             Instant.now().toString());
        payload.put("transactionType",       nvl(msg.getTransactionType()));
        payload.put("amount",                msg.getAmount());
        payload.put("currency",              nvl(msg.getCurrency()));
        payload.put("paymentPurpose",        nvl(msg.getPaymentPurpose()));
        payload.put("channel",               "RAPTOR_BANK_FORWARD");
        // Parties
        payload.put("senderAccountNumber",   nvl(msg.getSenderAccount()));
        payload.put("senderBankCode",        nvl(msg.getSenderBankCode()));
        payload.put("senderName",            nvl(msg.getSenderName()));
        payload.put("senderCountry",         nvl(msg.getSenderCountry()));
        payload.put("receiverAccountNumber", nvl(msg.getReceiverAccount()));
        payload.put("receiverBankCode",      nvl(msg.getReceiverBankCode()));
        payload.put("receiverName",          nvl(msg.getReceiverName()));
        payload.put("receiverCountry",       nvl(msg.getReceiverCountry()));
        // Traceability
        payload.put("raptorReference",       msg.getRaptorReference());
        payload.put("externalBankRef",       nvl(msg.getExternalReference()));
        return payload;
    }

    private RecordHeader header(String key, String value) {
        return new RecordHeader(key, (value != null ? value : "").getBytes(StandardCharsets.UTF_8));
    }

    private String nvl(String s) { return s != null ? s : ""; }
}
