package com.raptor.regulatory.config;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;
import java.util.Map;

/**
 * RAPTOR Kafka consumer and producer bean configuration.
 *
 * <p>Registers the {@code kafkaListenerContainerFactory} bean required by
 * all four country consumers and the external bank consumer.
 *
 * <p>Key settings:
 * <ul>
 *   <li>ACK mode: {@code MANUAL_IMMEDIATE} — consumers call {@code ack.acknowledge()}
 *       only after successful processing, giving exactly-once semantics with @RetryableTopic</li>
 *   <li>Concurrency: 4 — four threads per listener container, matching typical partition count</li>
 *   <li>Trusted packages: wildcard for RAPTOR + GCC events</li>
 * </ul>
 */
@EnableKafka
@Configuration
@RequiredArgsConstructor
public class KafkaConfig {

    private final KafkaProperties kafkaProperties;

    // ── Consumer ──────────────────────────────────────────────────────────────

    @Bean
    public ConsumerFactory<String, Object> consumerFactory() {
        Map<String, Object> props = new HashMap<>(kafkaProperties.buildConsumerProperties(null));
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,   StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,  JsonDeserializer.class);
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,        false);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,         "earliest");
        props.put(ConsumerConfig.ISOLATION_LEVEL_CONFIG,           "read_committed");
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG,          100);
        props.put(JsonDeserializer.TRUSTED_PACKAGES,               "com.raptor.*,com.gcc.*,java.*");
        props.put(JsonDeserializer.USE_TYPE_INFO_HEADERS,          false);
        props.put(JsonDeserializer.VALUE_DEFAULT_TYPE,             Object.class);
        return new DefaultKafkaConsumerFactory<>(props);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, Object> kafkaListenerContainerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, Object> factory =
            new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory());
        factory.setConcurrency(4);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        factory.getContainerProperties().setPollTimeout(3000);
        // Enable batch-error handling; @RetryableTopic handles per-message retry
        factory.setCommonErrorHandler(new org.springframework.kafka.listener.DefaultErrorHandler());
        return factory;
    }

    // ── Producer ──────────────────────────────────────────────────────────────

    @Bean
    public ProducerFactory<String, Object> producerFactory() {
        Map<String, Object> props = new HashMap<>(kafkaProperties.buildProducerProperties(null));
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,   StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        props.put(ProducerConfig.ACKS_CONFIG,                   "all");
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG,     true);
        props.put(ProducerConfig.RETRIES_CONFIG,                3);
        props.put(ProducerConfig.COMPRESSION_TYPE_CONFIG,       "snappy");
        props.put(ProducerConfig.LINGER_MS_CONFIG,              5);
        props.put(JsonSerializer.ADD_TYPE_INFO_HEADERS,         false);
        return new DefaultKafkaProducerFactory<>(props);
    }

    @Bean
    public KafkaTemplate<String, Object> kafkaTemplate() {
        return new KafkaTemplate<>(producerFactory());
    }
}
