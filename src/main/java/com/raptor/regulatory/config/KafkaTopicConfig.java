package com.raptor.regulatory.config;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * RAPTOR Kafka topic declarations.
 *
 * <p>Key design: <b>one inbound topic per country</b> from GCC.
 * Each topic has its own consumer group and concurrency setting,
 * enabling independent scaling per regulatory body.
 *
 * <pre>
 * GCC → gcc.regulatory.rbi.outbound    → RAPTOR RBI consumer
 * GCC → gcc.regulatory.npp.outbound    → RAPTOR NPP consumer
 * GCC → gcc.regulatory.fedwire.outbound → RAPTOR FEDWIRE consumer
 * GCC → gcc.regulatory.bacs.outbound   → RAPTOR BACS consumer
 *
 * RAPTOR → gcc.regulatory.ack.inbound  ← GCC consumes ACKs
 *
 * ExternalBank → raptor.external.bank.inbound → RAPTOR normalises + forwards
 * </pre>
 */
@Configuration
@RequiredArgsConstructor
public class KafkaTopicConfig {

    private final RaptorProperties props;

    // ── Inbound from GCC (per country) ────────────────────────────────────────
    @Bean public NewTopic rbiInboundTopic() {
        return topic(props.getKafka().getTopics().getRbiInbound(), 6);
    }
    @Bean public NewTopic nppInboundTopic() {
        return topic(props.getKafka().getTopics().getNppInbound(), 4);
    }
    @Bean public NewTopic fedwireInboundTopic() {
        return topic(props.getKafka().getTopics().getFedwireInbound(), 4);
    }
    @Bean public NewTopic bacsInboundTopic() {
        return topic(props.getKafka().getTopics().getBacsInbound(), 4);
    }

    // ── Outbound ACK to GCC ───────────────────────────────────────────────────
    @Bean public NewTopic gccAckOutboundTopic() {
        return topic(props.getKafka().getTopics().getGccAckOutbound(), 6);
    }

    // ── External bank inbound ─────────────────────────────────────────────────
    @Bean public NewTopic externalBankInboundTopic() {
        return topic(props.getKafka().getTopics().getExternalBankInbound(), 6);
    }

    // ── Internal per-country processing topics ────────────────────────────────
    @Bean public NewTopic rbiProcessingTopic() {
        return topic(props.getKafka().getTopics().getRbiProcessing(), 6);
    }
    @Bean public NewTopic nppProcessingTopic() {
        return topic(props.getKafka().getTopics().getNppProcessing(), 4);
    }
    @Bean public NewTopic fedwireProcessingTopic() {
        return topic(props.getKafka().getTopics().getFedwireProcessing(), 4);
    }
    @Bean public NewTopic bacsProcessingTopic() {
        return topic(props.getKafka().getTopics().getBacsProcessing(), 4);
    }

    // ── Dead-letter ───────────────────────────────────────────────────────────
    @Bean public NewTopic deadLetterTopic() {
        return topic(props.getKafka().getTopics().getDeadLetter(), 3);
    }

    private NewTopic topic(String name, int partitions) {
        return TopicBuilder.name(name).partitions(partitions).replicas(3).build();
    }
}
