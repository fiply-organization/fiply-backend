package com.fiply.ranks.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class RankEliteJob {

    private final RankElite elite;

    @Scheduled(cron = "${app.rank.elite-cron:0 0 10 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    @SchedulerLock(name = "ranks.elite-cut")
    void cut() {
        int moved = elite.cut();
        if (moved > 0) {
            log.info("Fiply Elite check moved {} players", moved);
        }
    }
}
