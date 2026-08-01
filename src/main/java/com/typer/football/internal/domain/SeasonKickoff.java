package com.typer.football.internal.domain;

import java.time.OffsetDateTime;

public record SeasonKickoff(Long seasonId, OffsetDateTime firstKickoff) {
}
