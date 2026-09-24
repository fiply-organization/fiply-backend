package com.typer.config;

import com.typer.IntegrationTest;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Import(EventPublicationResubmitterIntegrationTest.FlakyListenerConfig.class)
@TestPropertySource(properties = {
        "app.events.resubmit-interval=1s",
        "app.events.resubmit-min-age=0s"
})
class EventPublicationResubmitterIntegrationTest {

    @Autowired
    ApplicationEventPublisher publisher;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    FlakyListener listener;

    @Test
    void aListenerThatFailsOnceIsFinishedByTheJobAndItsPublicationIsGone() {
        UUID probe = UUID.randomUUID();

        transactionTemplate.executeWithoutResult(status -> publisher.publishEvent(new ResubmissionProbe(probe)));

        Awaitility.await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(listener.deliveries())
                    .as("the first delivery threw, so only the job could have delivered it again")
                    .isGreaterThanOrEqualTo(2);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from event_publication where serialized_event like ?",
                    Integer.class, "%" + probe + "%"))
                    .as("a completed publication is deleted, not kept")
                    .isZero();
        });
    }

    record ResubmissionProbe(UUID id) {
    }

    static class FlakyListener {

        private final AtomicInteger deliveries = new AtomicInteger();

        int deliveries() {
            return deliveries.get();
        }

        @ApplicationModuleListener
        void on(ResubmissionProbe probe) {
            if (deliveries.incrementAndGet() == 1) {
                throw new IllegalStateException("first delivery fails on purpose");
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FlakyListenerConfig {

        @Bean
        FlakyListener flakyListener() {
            return new FlakyListener();
        }
    }
}
