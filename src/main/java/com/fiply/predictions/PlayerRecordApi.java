package com.fiply.predictions;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface PlayerRecordApi {

    PlayerRecord recordOf(UUID userId);

    long matchesWithPoints(UUID userId, OffsetDateTime from, OffsetDateTime until);

    long scorersHit(UUID userId, OffsetDateTime from, OffsetDateTime until);

    record PlayerRecord(long scorers, long exactScores, long assists, long cards, long matches) {
    }
}
