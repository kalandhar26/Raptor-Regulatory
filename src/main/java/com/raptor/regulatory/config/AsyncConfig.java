package com.raptor.regulatory.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Slf4j
@Configuration
public class AsyncConfig {

    @Bean(name = "rbiProcessorExecutor")
    public Executor rbiProcessorExecutor() {
        return buildPool("rbi-proc-", 8, 30, 300);
    }

    @Bean(name = "nppProcessorExecutor")
    public Executor nppProcessorExecutor() {
        return buildPool("npp-proc-", 6, 20, 200);
    }

    @Bean(name = "fedwireProcessorExecutor")
    public Executor fedwireProcessorExecutor() {
        return buildPool("fedwire-proc-", 6, 20, 200);
    }

    @Bean(name = "bacsProcessorExecutor")
    public Executor bacsProcessorExecutor() {
        return buildPool("bacs-proc-", 4, 15, 100);
    }

    @Bean(name = "ackPublishExecutor")
    public Executor ackPublishExecutor() {
        return buildPool("ack-pub-", 5, 20, 500);
    }

    private Executor buildPool(String prefix, int core, int max, int queue) {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(core);
        ex.setMaxPoolSize(max);
        ex.setQueueCapacity(queue);
        ex.setThreadNamePrefix(prefix);
        ex.setRejectedExecutionHandler((r, e) -> {
            log.error("Pool [{}] saturated — running in caller", prefix);
            if (!e.isShutdown()) r.run();
        });
        ex.setWaitForTasksToCompleteOnShutdown(true);
        ex.setAwaitTerminationSeconds(30);
        ex.initialize();
        return ex;
    }
}
