package com.raptor.regulatory.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * Type-safe configuration bound to the {@code raptor:} block in application.yml.
 */
@Data
@ConfigurationProperties(prefix = "raptor")
public class RaptorProperties {

    private KafkaProperties       kafka       = new KafkaProperties();
    private Map<String, CountryConfig> countries = new HashMap<>();
    private ProcessingProperties  processing  = new ProcessingProperties();

    @Data
    public static class KafkaProperties {
        private ConsumerGroups consumerGroups = new ConsumerGroups();
        private Topics         topics         = new Topics();

        @Data
        public static class ConsumerGroups {
            private String rbi;
            private String npp;
            private String fedwire;
            private String bacs;
        }

        @Data
        public static class Topics {
            // Inbound from GCC
            private String rbiInbound;
            private String nppInbound;
            private String fedwireInbound;
            private String bacsInbound;
            // Outbound ACK to GCC
            private String gccAckOutbound;
            // External bank inbound
            private String externalBankInbound;
            // Internal processing topics
            private String rbiProcessing;
            private String nppProcessing;
            private String fedwireProcessing;
            private String bacsProcessing;
            // DLQ
            private String deadLetter;
        }
    }

    @Data
    public static class CountryConfig {
        private String regulatoryBody;
        private String currency;
        private String settlementScheme;
        private String processingCutOff;
        private String timezone;
        private int    ackTimeoutSeconds;
    }

    @Data
    public static class ProcessingProperties {
        private int ackTimeoutMinutes  = 30;
        private int maxRetryAttempts   = 3;
        private long retryBackoffMs    = 2000;
        private int idempotencyTtlHours = 24;
    }
}
