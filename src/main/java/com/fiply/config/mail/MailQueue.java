package com.fiply.config.mail;

import com.fiply.shared.LogMasking;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Component
public class MailQueue {

    private final MailOutbox outbox;
    private final TaskExecutor executor;
    private final TaskExecutor codeExecutor;
    private final int attempts;
    private final Duration retryDelay;
    private final Clock clock;
    private final Instant countingSince;
    private final AtomicLong sent = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();
    private final AtomicReference<Instant> lastSentAt = new AtomicReference<>();
    private final AtomicReference<Instant> lastFailedAt = new AtomicReference<>();

    public MailQueue(MailOutbox outbox, @Qualifier("mailExecutor") TaskExecutor executor,
                     @Qualifier("codeMailExecutor") TaskExecutor codeExecutor,
                     @Value("${app.mail.queue.attempts:3}") int attempts,
                     @Value("${app.mail.queue.retry-delay:2s}") Duration retryDelay,
                     Clock clock) {
        this.outbox = outbox;
        this.executor = executor;
        this.codeExecutor = codeExecutor;
        this.attempts = Math.max(1, attempts);
        this.retryDelay = retryDelay;
        this.clock = clock;
        this.countingSince = clock.instant();
    }

    public Stats stats() {
        int waiting = waiting(executor) + waiting(codeExecutor);
        return new Stats(sent.get(), failed.get(), lastSentAt.get(), lastFailedAt.get(), waiting, countingSince);
    }

    public void enqueue(BrandedMail mail) {
        executor.execute(() -> deliver(mail));
    }

    public void enqueueCode(BrandedMail mail) {
        codeExecutor.execute(() -> deliver(mail));
    }

    private static int waiting(TaskExecutor executor) {
        return executor instanceof ThreadPoolTaskExecutor pool ? pool.getQueueSize() : 0;
    }

    void deliver(BrandedMail mail) {
        for (int attempt = 1; ; attempt++) {
            try {
                outbox.send(mail);
                sent.incrementAndGet();
                lastSentAt.set(clock.instant());
                return;
            } catch (MailPreparationException | MailParseException e) {
                log.error("Email could not be built, not retrying: {}", LogMasking.describe(e));
                markFailed();
                return;
            } catch (MailException e) {
                if (attempt >= attempts) {
                    log.error("Email could not be sent after {} attempts: {}", attempt, LogMasking.describe(e));
                    markFailed();
                    return;
                }
                log.warn("Email send attempt {} failed, retrying in {}: {}", attempt, retryDelay,
                        LogMasking.describe(e));
                if (!pause(retryDelay.multipliedBy(attempt))) {
                    log.error("Email retry interrupted after {} attempts", attempt);
                    markFailed();
                    return;
                }
            }
        }
    }

    private void markFailed() {
        failed.incrementAndGet();
        lastFailedAt.set(clock.instant());
    }

    private static boolean pause(Duration delay) {
        try {
            Thread.sleep(delay);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public record Stats(long sent, long failed, Instant lastSentAt, Instant lastFailedAt, int waiting,
                        Instant countingSince) {
    }
}
