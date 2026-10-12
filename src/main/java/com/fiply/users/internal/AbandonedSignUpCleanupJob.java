package com.fiply.users.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class AbandonedSignUpCleanupJob {

    private final SignUpAbandonService signUpAbandonService;

    @Scheduled(cron = "${app.account.abandoned-sign-up-cron:0 10 5 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    @SchedulerLock(name = "users.abandoned-sign-up-cleanup")
    void removeAbandonedSignUps() {
        int removed = signUpAbandonService.removeAbandoned();
        if (removed > 0) {
            log.info("Removed {} sign-ups that never chose a nickname", removed);
        }
    }
}
