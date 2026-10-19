package com.fiply.users.internal.mail;

import com.fiply.shared.LogMasking;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
public class MailQueue {

    private final MailOutbox outbox;
    private final TaskExecutor executor;
    private final int attempts;
    private final Duration retryDelay;

    public MailQueue(MailOutbox outbox, @Qualifier("mailExecutor") TaskExecutor executor,
                     @Value("${app.mail.queue.attempts:3}") int attempts,
                     @Value("${app.mail.queue.retry-delay:2s}") Duration retryDelay) {
        this.outbox = outbox;
        this.executor = executor;
        this.attempts = Math.max(1, attempts);
        this.retryDelay = retryDelay;
    }

    public void enqueue(BrandedMail mail) {
        executor.execute(() -> deliver(mail));
    }

    void deliver(BrandedMail mail) {
        for (int attempt = 1; ; attempt++) {
            try {
                outbox.send(mail);
                return;
            } catch (MailPreparationException | MailParseException e) {
                log.error("Email could not be built, not retrying: {}", LogMasking.describe(e));
                return;
            } catch (MailException e) {
                if (attempt >= attempts) {
                    log.error("Email could not be sent after {} attempts: {}", attempt, LogMasking.describe(e));
                    return;
                }
                log.warn("Email send attempt {} failed, retrying in {}: {}", attempt, retryDelay,
                        LogMasking.describe(e));
                if (!pause(retryDelay.multipliedBy(attempt))) {
                    log.error("Email retry interrupted after {} attempts", attempt);
                    return;
                }
            }
        }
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
}
