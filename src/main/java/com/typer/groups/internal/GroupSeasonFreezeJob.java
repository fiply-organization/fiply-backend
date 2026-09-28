package com.typer.groups.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class GroupSeasonFreezeJob {

    private final GroupSeasons groupSeasons;

    @Scheduled(cron = "${groups.season-freeze.cron:0 20 * * * *}")
    void freezeFinishedSeasons() {
        int frozen = groupSeasons.freezeEveryFinishedSeason();
        if (frozen > 0) {
            log.info("Froze the final standing of {} group seasons", frozen);
        }
    }
}
