package com.typer.football.internal.domain;

import java.time.OffsetDateTime;

public record RoundTally(Long seasonId, String round, Long fixtures, Long done, OffsetDateTime firstPendingKickoff,
                         OffsetDateTime lastKickoff) {
}
