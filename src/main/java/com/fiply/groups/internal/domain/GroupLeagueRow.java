package com.fiply.groups.internal.domain;

import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.CountedSeason;

import java.time.OffsetDateTime;
import java.util.UUID;

public record GroupLeagueRow(UUID groupId, long leagueApiId, int seasonYear, OffsetDateTime countedFrom,
                             OffsetDateTime finishedAt) {

    public CompetitionSeason season() {
        return new CompetitionSeason(leagueApiId, seasonYear);
    }

    public CountedSeason counted() {
        return new CountedSeason(season(), countedFrom);
    }

    public boolean active() {
        return finishedAt == null;
    }
}
