package com.fiply.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = {"applicationTaskExecutor", "taskExecutor"})
    ThreadPoolTaskExecutor applicationTaskExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.build();
    }

    @Bean(name = "pushExecutor")
    ThreadPoolTaskExecutor pushExecutor(ThreadPoolTaskExecutorBuilder builder,
                                        @Value("${app.push.pool-size:2}") int poolSize) {
        return builder.corePoolSize(poolSize).threadNamePrefix("push-").build();
    }

    @Bean(name = "mailExecutor")
    ThreadPoolTaskExecutor mailExecutor(ThreadPoolTaskExecutorBuilder builder,
                                        @Value("${app.mail.queue.pool-size:4}") int poolSize,
                                        @Value("${app.mail.queue.capacity:1000}") int capacity) {
        return builder.corePoolSize(poolSize).maxPoolSize(poolSize).queueCapacity(capacity)
                .threadNamePrefix("mail-").build();
    }

    @Bean(name = "codeMailExecutor")
    ThreadPoolTaskExecutor codeMailExecutor(ThreadPoolTaskExecutorBuilder builder,
                                            @Value("${app.mail.code-queue.pool-size:2}") int poolSize,
                                            @Value("${app.mail.code-queue.capacity:1000}") int capacity) {
        return builder.corePoolSize(poolSize).maxPoolSize(poolSize).queueCapacity(capacity)
                .threadNamePrefix("code-mail-").build();
    }
}
