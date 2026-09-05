package com.typer.leaderboard.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class LeaderboardSnapshotJob {

    private final LeaderboardStore store;

    @Scheduled(cron = "${app.leaderboard.snapshot-cron:0 0 4 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    void takeSnapshot() {
        store.snapshotPositions();
        log.info("Leaderboard positions snapshotted for movement badges");
    }
}
