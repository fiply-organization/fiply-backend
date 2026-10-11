package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class LivePollSchedulerIntegrationTest {

    @Autowired
    ApplicationContext context;

    @Test
    void theLivePollRunsOnASchedulerOfItsOwn() throws NoSuchMethodException {
        Scheduled scheduled = LiveFixtureSyncService.class.getMethod("syncLiveFixtures").getAnnotation(Scheduled.class);

        assertThat(scheduled.scheduler()).isEqualTo(FootballSyncConfig.LIVE_POLL_SCHEDULER);
        assertThat(context.getBean(FootballSyncConfig.LIVE_POLL_SCHEDULER, SimpleAsyncTaskScheduler.class)
                .getThreadNamePrefix()).isEqualTo("live-poll-");
    }

    @Test
    void everyOtherJobKeepsTheDefaultSchedulerInsteadOfMovingOntoTheLivePollThread() {
        SimpleAsyncTaskScheduler defaults = context.getBean("taskScheduler", SimpleAsyncTaskScheduler.class);

        assertThat(defaults)
                .as("a second scheduler bean makes Boot drop its own, and every job would follow the live poll")
                .isNotSameAs(context.getBean(FootballSyncConfig.LIVE_POLL_SCHEDULER));
        assertThat(defaults.getConcurrencyLimit())
                .as("still built from spring.task.scheduling.*")
                .isEqualTo(1);
    }
}
