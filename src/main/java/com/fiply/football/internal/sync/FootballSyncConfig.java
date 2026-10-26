package com.fiply.football.internal.sync;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.task.SimpleAsyncTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

@Configuration
@EnableConfigurationProperties({FootballSyncProperties.class, MediaMirrorProperties.class})
class FootballSyncConfig {

    static final String LIVE_POLL_SCHEDULER = "livePollScheduler";

    @Bean(name = LIVE_POLL_SCHEDULER)
    SimpleAsyncTaskScheduler livePollScheduler(SimpleAsyncTaskSchedulerBuilder builder) {
        return builder.threadNamePrefix("live-poll-").build();
    }
}
