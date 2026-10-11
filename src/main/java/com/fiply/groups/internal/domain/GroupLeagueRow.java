package com.fiply.groups.internal.domain;

import com.fiply.shared.game.CompetitionSeason;

import java.time.OffsetDateTime;
import java.util.UUID;

public record GroupLeagueRow(UUID groupId, long leagueApiId, int seasonYear, OffsetDateTime finishedAt) {

    public CompetitionSeason season() {
        return new CompetitionSeason(leagueApiId, seasonYear);
    }

    public boolean active() {
        return finishedAt == null;
    }
}
