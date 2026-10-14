package com.fiply.football.internal.domain;

import java.time.OffsetDateTime;

public record SeasonKickoffSpan(Long seasonId, OffsetDateTime firstKickoff, OffsetDateTime lastKickoff,
                                Long stillOpen) {
}
