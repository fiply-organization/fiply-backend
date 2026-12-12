package com.fiply.users.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class EndedSuspensionJob {

    private final AdminAccountService adminAccountService;

    @Scheduled(cron = "${app.account.ended-suspension-cron:0 */5 * * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    @SchedulerLock(name = "users.ended-suspensions")
    void reinstateEndedSuspensions() {
        int reinstated = adminAccountService.reinstateEndedSuspensions();
        if (reinstated > 0) {
            log.info("Reinstated {} accounts whose suspension ran out", reinstated);
        }
    }
}
