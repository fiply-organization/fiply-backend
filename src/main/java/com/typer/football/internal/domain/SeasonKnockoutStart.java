package com.typer.football.internal.domain;

import java.time.OffsetDateTime;

public record SeasonKnockoutStart(Long seasonId, OffsetDateTime firstKickoff) {
}
