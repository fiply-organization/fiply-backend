package com.typer.predictions;

import java.util.UUID;

public interface PlayerRecordApi {

    PlayerRecord recordOf(UUID userId);

    record PlayerRecord(long settledBets, long exactScores, long seasonMarketHits, long points) {
    }
}
