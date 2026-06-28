package com.raptor.regulatory.kafka.producer;

import com.raptor.regulatory.adapter.AdapterResult;
import com.raptor.regulatory.config.RaptorProperties;
import com.raptor.regulatory.domain.enums.AcknowledgementStatus;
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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publishes regulatory ACK events to {@code gcc.regulatory.ack.inbound}.
 * GCC consumes this topic to update ClearingMessage status and forward to PLUTUS.
 *
 * <p>Each ACK payload is a normalised JSON map that GCC's
 * {@code RegulatoryAckConsumer} deserialises into a {@code RegulatoryAckEvent}.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GccAckProducer {

    private static final int SEND_TIMEOUT_SECONDS = 10;

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final RaptorProperties               raptorProperties;
    private final MeterRegistry                  meterRegistry;

    /**
     * Publishes a settlement/rejection ACK to GCC.
     *
     * @param message the processed regulatory message
     * @param result  the adapter result from the country-specific submission
     */
    public void publishAckToGcc(RegulatoryMessage message, AdapterResult result) {
        String topic = raptorProperties.getKafka().getTopics().getGccAckOutbound();
        String key   = message.getGccReference() != null
            ? message.getGccReference() : message.getRaptorReference();

        Map<String, Object> payload = buildAckPayload(message, result);

        ProducerRecord<String, Object> record = new ProducerRecord<>(topic, key, payload);
        record.headers()
            .add(header("eventType",       "REGULATORY_ACK"))
            .add(header("sourceSystem",    "RAPTOR"))
            .add(header("regulatoryBody",  message.getRegulatoryBody().name()))
            .add(header("countryCode",     message.getCountryCode()))
            .add(header("gccReference",    nvl(message.getGccReference())))
            .add(header("raptorReference", message.getRaptorReference()))
            .add(header("timestamp",       Instant.now().toString()))
            .add(header("correlationId",   UUID.randomUUID().toString()));

        try {
            kafkaTemplate.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            log.info("ACK published to GCC | gccRef={} | raptorRef={} | status={} | regRef={}",
                message.getGccReference(), message.getRaptorReference(),
                result.getStatus(), result.getRegulatoryReference());

            meterRegistry.counter("raptor.ack.published",
                "body",   message.getRegulatoryBody().name(),
                "status", result.getStatus().name()).increment();

        } catch (ExecutionException | InterruptedException | TimeoutException ex) {
            log.error("Failed to publish ACK to GCC | raptorRef={} | error={}",
                message.getRaptorReference(), ex.getMessage());
            meterRegistry.counter("raptor.ack.publish.failure",
                "body", message.getRegulatoryBody().name()).increment();
            Thread.currentThread().interrupt();
            throw new com.raptor.regulatory.exception.AckPublishException(
                "Failed to publish ACK to GCC: " + ex.getMessage(),
                message.getRaptorReference(), ex);
        }
    }

    /**
     * Publishes a failure/error ACK to GCC when RAPTOR cannot process the message.
     */
    public void publishErrorAckToGcc(RegulatoryMessage message, String errorCode, String reason) {
        AdapterResult errorResult = AdapterResult.builder()
            .status(AcknowledgementStatus.ERROR)
            .statusCode(errorCode)
            .statusMessage(reason)
            .rawResponse("<error>" + reason + "</error>")
            .synchronousSettlement(true)
            .build();
        publishAckToGcc(message, errorResult);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Map<String, Object> buildAckPayload(RegulatoryMessage message, AdapterResult result) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId",              UUID.randomUUID().toString());
        payload.put("gccReference",         nvl(message.getGccReference()));
        payload.put("plutusReference",      nvl(message.getPlutusReference()));
        payload.put("raptorReference",      message.getRaptorReference());
        payload.put("regulatoryBody",       message.getRegulatoryBody().name());
        payload.put("status",               result.getStatus().name());
        payload.put("statusCode",           nvl(result.getStatusCode()));
        payload.put("statusMessage",        nvl(result.getStatusMessage()));
        payload.put("regulatoryReference",  nvl(result.getRegulatoryReference()));
        payload.put("rawRegulatoryResponse",nvl(result.getRawResponse()));
        payload.put("regulatoryTimestamp",  Instant.now().toString());
        payload.put("receivedAt",           Instant.now().toString());
        payload.put("correlationId",        UUID.randomUUID().toString());
        if (result.getStatus() == AcknowledgementStatus.REJECTED
                || result.getStatus() == AcknowledgementStatus.ERROR) {
            payload.put("errorCode",        nvl(result.getStatusCode()));
            payload.put("errorDescription", nvl(result.getStatusMessage()));
        }
        return payload;
    }

    private RecordHeader header(String key, String value) {
        return new RecordHeader(key, (value != null ? value : "").getBytes(StandardCharsets.UTF_8));
    }

    private String nvl(String s) { return s != null ? s : ""; }
}
