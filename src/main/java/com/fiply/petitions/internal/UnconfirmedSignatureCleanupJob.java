package com.fiply.petitions.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class UnconfirmedSignatureCleanupJob {

    private final PetitionService petitionService;

    @Scheduled(cron = "${app.petitions.cleanup-cron:0 40 5 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    @SchedulerLock(name = "petitions.unconfirmed-cleanup")
    void removeUnconfirmed() {
        int removed = petitionService.removeUnconfirmed();
        if (removed > 0) {
            log.info("Removed {} petition signatures that were never confirmed", removed);
        }
    }
}
