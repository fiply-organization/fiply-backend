package com.fiply.achievements.internal.port;

import com.fiply.achievements.internal.PlayerRecord;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface PlayerRecordPort {

    PlayerRecord of(UUID userId);

    long matchesWithPoints(UUID userId, OffsetDateTime from, OffsetDateTime until);

    long scorersHit(UUID userId, OffsetDateTime from, OffsetDateTime until);

    boolean isActive(UUID userId);
}
