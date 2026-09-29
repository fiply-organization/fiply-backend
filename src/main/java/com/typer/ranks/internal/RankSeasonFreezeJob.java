package com.typer.ranks.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class RankSeasonFreezeJob {

    private final RankService rankService;

    @Scheduled(cron = "${app.rank.season.freeze-cron:0 30 5 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    void freezeFinishedSeasons() {
        int frozen = rankService.freezeFinishedSeasons();
        if (frozen > 0) {
            log.info("Froze {} finished rank seasons", frozen);
        }
    }
}
