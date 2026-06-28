package com.raptor.regulatory.scheduler;

import com.raptor.regulatory.adapter.AdapterResult;
import com.raptor.regulatory.config.RaptorProperties;
import com.raptor.regulatory.domain.enums.AcknowledgementStatus;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.kafka.producer.GccAckProducer;
import com.raptor.regulatory.repository.RaptorIdempotencyRepository;
import com.raptor.regulatory.repository.RegulatoryMessageRepository;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Scheduled jobs for RAPTOR maintenance:
 * <ul>
 *   <li>ACK timeout detection — messages stuck in ACK_PENDING</li>
 *   <li>Idempotency record purge</li>
 *   <li>Stale message cleanup</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RaptorScheduler {

    private final RegulatoryMessageRepository messageRepository;
    private final RaptorIdempotencyRepository idempotencyRepository;
    private final GccAckProducer              gccAckProducer;
    private final RaptorProperties            raptorProperties;
    private final MeterRegistry               meterRegistry;

    /** Detect messages stuck in ACK_PENDING beyond their timeout. */
    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT2M")
    @Transactional
    public void detectAckTimeouts() {
        int timeoutMinutes = raptorProperties.getProcessing().getAckTimeoutMinutes();
        Instant cutoff = Instant.now().minusSeconds(timeoutMinutes * 60L);

        List<com.raptor.regulatory.domain.model.RegulatoryMessage> stale =
            messageRepository.findStaleMessages(MessageStatus.ACK_PENDING, cutoff,
                PageRequest.of(0, 50));

        if (stale.isEmpty()) return;

        log.warn("Detected {} ACK-pending message(s) beyond {}min timeout", stale.size(), timeoutMinutes);

        stale.forEach(message -> {
            try {
                message.markFailed("ACK timeout after " + timeoutMinutes + " minutes");
                message.transitionTo(MessageStatus.TIMEOUT, "ACK not received within SLA");
                messageRepository.save(message);

                // Notify GCC of the timeout
                AdapterResult timeoutResult = AdapterResult.builder()
                    .status(AcknowledgementStatus.ERROR)
                    .statusCode("TIMEOUT")
                    .statusMessage("ACK timeout: no response from regulatory body in " + timeoutMinutes + " min")
                    .rawResponse("<timeout/>")
                    .synchronousSettlement(false)
                    .build();

                gccAckProducer.publishAckToGcc(message, timeoutResult);

                meterRegistry.counter("raptor.ack.timeout",
                    "body", message.getRegulatoryBody().name()).increment();

                log.warn("ACK timeout reported to GCC | raptorRef={} | body={}",
                    message.getRaptorReference(), message.getRegulatoryBody());

            } catch (Exception ex) {
                log.error("Error handling ACK timeout | raptorRef={} | error={}",
                    message.getRaptorReference(), ex.getMessage());
            }
        });
    }

    /** Purge expired idempotency records (hourly). */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    @Transactional
    public void purgeIdempotencyRecords() {
        int deleted = idempotencyRepository.deleteExpiredRecords(Instant.now());
        if (deleted > 0) {
            log.info("Purged {} expired idempotency record(s)", deleted);
        }
    }

    /** Log daily throughput stats per country (every midnight). */
    @Scheduled(cron = "0 0 0 * * *")
    public void dailyStats() {
        Instant from = Instant.now().minusSeconds(86400);
        log.info("=== RAPTOR Daily Stats ===");
        for (com.raptor.regulatory.domain.enums.RegulatoryBody body :
             com.raptor.regulatory.domain.enums.RegulatoryBody.values()) {
            long settled = messageRepository.countByBodyAndStatusSince(body, MessageStatus.SETTLED, from);
            long failed  = messageRepository.countByBodyAndStatusSince(body, MessageStatus.FAILED,  from);
            log.info("[{}] Settled={} | Failed={}", body, settled, failed);
            meterRegistry.gauge("raptor.daily.settled", settled);
        }
    }
}
