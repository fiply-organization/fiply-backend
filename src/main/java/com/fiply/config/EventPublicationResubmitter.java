package com.fiply.config;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
class EventPublicationResubmitter {

    private static final int BATCH_SIZE = 200;
    private static final int MAX_IN_FLIGHT = 4;

    private final FailedEventPublications failedPublications;
    private final ResubmissionOptions options;

    EventPublicationResubmitter(FailedEventPublications failedPublications,
                                @Value("${app.events.resubmit-min-age}") Duration minAge) {
        this.failedPublications = failedPublications;
        this.options = ResubmissionOptions.defaults()
                .withMinAge(minAge)
                .withBatchSize(BATCH_SIZE)
                .withMaxInFlight(MAX_IN_FLIGHT);
    }

    @Scheduled(fixedDelayString = "${app.events.resubmit-interval}",
            initialDelayString = "${app.events.resubmit-interval}")
    @SchedulerLock(name = "events.resubmit-failed")
    void resubmitFailed() {
        failedPublications.resubmit(options);
    }
}
