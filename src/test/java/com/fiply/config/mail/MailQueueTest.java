package com.fiply.config.mail;

import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class MailQueueTest {

    private static final BrandedMail MAIL = BrandedMail.withCode("jan@example.com", Locale.ENGLISH, "Your code",
            "Sign in", "Enter this code.", "113403", List.of());

    private final MailOutbox outbox = mock(MailOutbox.class);
    private final MailQueue queue = new MailQueue(outbox, new SyncTaskExecutor(), new SyncTaskExecutor(), 3, Duration.ZERO,
            Clock.systemUTC());

    @Test
    void aProviderHiccupIsRetriedUntilTheMailGoesOut() {
        doThrow(new MailSendException("454 Throttling failure: Maximum sending rate exceeded"))
                .doNothing()
                .when(outbox).send(MAIL);

        queue.enqueue(MAIL);

        verify(outbox, times(2)).send(MAIL);
    }

    @Test
    void theQueueGivesUpAfterTheLastAttempt() {
        doThrow(new MailSendException("connection refused")).when(outbox).send(MAIL);

        queue.enqueue(MAIL);

        verify(outbox, times(3)).send(MAIL);
    }

    @Test
    void aMailThatCannotBeBuiltIsNotRetried() {
        doThrow(new MailPreparationException("bad template")).when(outbox).send(MAIL);

        queue.enqueue(MAIL);

        verify(outbox).send(MAIL);
    }

    @Test
    void aFullQueueRefusesTheMailSoTheCallerCanAnswer503() throws Exception {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.initialize();
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch busy = new CountDownLatch(1);
        doAnswer(invocation -> {
            busy.countDown();
            release.await(5, TimeUnit.SECONDS);
            return null;
        }).doNothing().when(outbox).send(MAIL);
        MailQueue small = new MailQueue(outbox, executor, new SyncTaskExecutor(), 1, Duration.ZERO, Clock.systemUTC());
        try {
            small.enqueue(MAIL);
            busy.await(5, TimeUnit.SECONDS);
            small.enqueue(MAIL);

            assertThatThrownBy(() -> small.enqueue(MAIL)).isInstanceOf(TaskRejectedException.class);
        } finally {
            release.countDown();
            executor.shutdown();
        }
    }
}
