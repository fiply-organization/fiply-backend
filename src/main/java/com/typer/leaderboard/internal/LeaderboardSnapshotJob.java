package com.typer.leaderboard.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

@Component
@RequiredArgsConstructor
@Slf4j
class LeaderboardSnapshotJob {

    private final LeaderboardStore store;
    private final Clock clock;

    @Scheduled(cron = "${app.leaderboard.snapshot-cron:0 0 4 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    void takeSnapshot() {
        store.snapshotPositions(clock.instant());
        log.info("Leaderboard positions snapshotted for movement badges");
    }
}
