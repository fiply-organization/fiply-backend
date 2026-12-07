package com.fiply.moderation.internal;

import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailProperties;
import com.fiply.config.mail.MailQueue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Component
class ReportAlert {

    private static final Locale LOCALE = Locale.of("pl");
    private static final String ADMIN_REPORTS_PATH = "/admin#reports";

    private final MailQueue mailQueue;
    private final MessageSource messages;
    private final MailProperties mailProperties;
    private final String recipient;

    ReportAlert(MailQueue mailQueue, MessageSource messages, MailProperties mailProperties,
                @Value("${app.moderation.report-alert-email:}") String recipient) {
        this.mailQueue = mailQueue;
        this.messages = messages;
        this.mailProperties = mailProperties;
        this.recipient = recipient.strip();
    }

    void afterCommit(UUID reportId, UUID reportedId, ReportReason reason) {
        if (recipient.isEmpty()) {
            return;
        }
        BrandedMail mail = BrandedMail.withAction(recipient, LOCALE,
                message("mail.reportAlert.subject", reason.name()),
                message("mail.reportAlert.heading"),
                message("mail.reportAlert.intro", reason.name(), reportId.toString(), reportedId.toString()),
                new BrandedMail.Action(message("mail.reportAlert.button"),
                        mailProperties.siteUrl() + ADMIN_REPORTS_PATH),
                List.of());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mailQueue.enqueue(mail);
                } catch (TaskRejectedException e) {
                    log.error("Report alert for report {} was not queued, the mail queue is full", reportId);
                }
            }
        });
    }

    private String message(String key, Object... args) {
        return messages.getMessage(key, args, LOCALE);
    }
}
