package com.raptor.regulatory.kafka.consumer;

import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.domain.event.GccDispatchedEvent;
import com.raptor.regulatory.processor.RegulatoryMessageProcessor;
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

/**
 * RBI India Consumer — listens on {@code gcc.regulatory.rbi.outbound}.
 *
 * <p>Dedicated consumer group: {@code raptor-rbi-consumer-group}
 * Each consumer group can be independently scaled by increasing
 * Kafka partition count and Spring {@code listener.concurrency}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RbiInboundConsumer {

    private final RegulatoryMessageProcessor processor;
    private final MeterRegistry              meterRegistry;

    @KafkaListener(
        topics   = "#{@raptorProperties.kafka.topics.rbiInbound}",
        groupId  = "#{@raptorProperties.kafka.consumerGroups.rbi}",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @RetryableTopic(
        attempts = "4",
        backoff  = @Backoff(delay = 2000, multiplier = 2),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        dltTopicSuffix = ".dlq", autoCreateTopics = "true"
    )
    public void onRbiMessage(ConsumerRecord<String, GccDispatchedEvent> record,
                             Acknowledgment acknowledgment) {
        process(record, acknowledgment, RegulatoryBody.RBIIND);
    }

    private void process(ConsumerRecord<String, GccDispatchedEvent> record,
                         Acknowledgment ack, RegulatoryBody body) {
        GccDispatchedEvent event = record.value();
        log.info("[{}] Received | gccRef={} | partition={} | offset={}",
            body, event.getGccReference(), record.partition(), record.offset());
        meterRegistry.counter("raptor.inbound.received", "body", body.name()).increment();
        try {
            processor.process(event, body);
            ack.acknowledge();
        } catch (Exception ex) {
            log.error("[{}] Processing failed | gccRef={} | error={}",
                body, event.getGccReference(), ex.getMessage(), ex);
            meterRegistry.counter("raptor.inbound.error", "body", body.name()).increment();
            throw ex;
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * NPP Australia Consumer — listens on {@code gcc.regulatory.npp.outbound}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class NppInboundConsumer {

    private final RegulatoryMessageProcessor processor;
    private final MeterRegistry              meterRegistry;

    @KafkaListener(
        topics   = "#{@raptorProperties.kafka.topics.nppInbound}",
        groupId  = "#{@raptorProperties.kafka.consumerGroups.npp}",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @RetryableTopic(
        attempts = "4",
        backoff  = @Backoff(delay = 1000, multiplier = 2),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        dltTopicSuffix = ".dlq", autoCreateTopics = "true"
    )
    public void onNppMessage(ConsumerRecord<String, GccDispatchedEvent> record,
                             Acknowledgment acknowledgment) {
        GccDispatchedEvent event = record.value();
        log.info("[NPP] Received | gccRef={} | partition={} | offset={}",
            event.getGccReference(), record.partition(), record.offset());
        meterRegistry.counter("raptor.inbound.received", "body", "NPPAUS").increment();
        try {
            processor.process(event, RegulatoryBody.NPPAUS);
            acknowledgment.acknowledge();
        } catch (Exception ex) {
            log.error("[NPP] Error | gccRef={} | error={}", event.getGccReference(), ex.getMessage(), ex);
            meterRegistry.counter("raptor.inbound.error", "body", "NPPAUS").increment();
            throw ex;
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * FEDWIRE USA Consumer — listens on {@code gcc.regulatory.fedwire.outbound}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class FedwireInboundConsumer {

    private final RegulatoryMessageProcessor processor;
    private final MeterRegistry              meterRegistry;

    @KafkaListener(
        topics   = "#{@raptorProperties.kafka.topics.fedwireInbound}",
        groupId  = "#{@raptorProperties.kafka.consumerGroups.fedwire}",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @RetryableTopic(
        attempts = "4",
        backoff  = @Backoff(delay = 1000, multiplier = 2),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        dltTopicSuffix = ".dlq", autoCreateTopics = "true"
    )
    public void onFedwireMessage(ConsumerRecord<String, GccDispatchedEvent> record,
                                 Acknowledgment acknowledgment) {
        GccDispatchedEvent event = record.value();
        log.info("[FEDWIRE] Received | gccRef={} | partition={} | offset={}",
            event.getGccReference(), record.partition(), record.offset());
        meterRegistry.counter("raptor.inbound.received", "body", "FEDWIRE").increment();
        try {
            processor.process(event, RegulatoryBody.FEDWIRE);
            acknowledgment.acknowledge();
        } catch (Exception ex) {
            log.error("[FEDWIRE] Error | gccRef={} | error={}", event.getGccReference(), ex.getMessage(), ex);
            meterRegistry.counter("raptor.inbound.error", "body", "FEDWIRE").increment();
            throw ex;
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * BACS UK Consumer — listens on {@code gcc.regulatory.bacs.outbound}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class BacsInboundConsumer {

    private final RegulatoryMessageProcessor processor;
    private final MeterRegistry              meterRegistry;

    @KafkaListener(
        topics   = "#{@raptorProperties.kafka.topics.bacsInbound}",
        groupId  = "#{@raptorProperties.kafka.consumerGroups.bacs}",
        containerFactory = "kafkaListenerContainerFactory"
    )
    @RetryableTopic(
        attempts = "4",
        backoff  = @Backoff(delay = 2000, multiplier = 2),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        dltTopicSuffix = ".dlq", autoCreateTopics = "true"
    )
    public void onBacsMessage(ConsumerRecord<String, GccDispatchedEvent> record,
                              Acknowledgment acknowledgment) {
        GccDispatchedEvent event = record.value();
        log.info("[BACS] Received | gccRef={} | partition={} | offset={}",
            event.getGccReference(), record.partition(), record.offset());
        meterRegistry.counter("raptor.inbound.received", "body", "BACS").increment();
        try {
            processor.process(event, RegulatoryBody.BACS);
            acknowledgment.acknowledge();
        } catch (Exception ex) {
            log.error("[BACS] Error | gccRef={} | error={}", event.getGccReference(), ex.getMessage(), ex);
            meterRegistry.counter("raptor.inbound.error", "body", "BACS").increment();
            throw ex;
        }
    }
}
