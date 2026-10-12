package com.fiply.predictions.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "predictions.season-markets.resolution.enabled", havingValue = "true", matchIfMissing = true)
class SeasonMarketResolutionScheduler {

    private final SeasonMarketResolver resolver;

    @Scheduled(cron = "${predictions.season-markets.resolution.cron:0 30 4 * * *}")
    @SchedulerLock(name = "predictions.season-market-resolution")
    void resolveSettledSeasons() {
        int settled = resolver.resolveSettledSeasons();
        if (settled > 0) {
            log.info("Settled {} season-market predictions", settled);
        }
    }
}
