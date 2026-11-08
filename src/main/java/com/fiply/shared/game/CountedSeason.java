package com.fiply.shared.game;

import java.time.OffsetDateTime;

public record CountedSeason(CompetitionSeason season, OffsetDateTime countedFrom) {
}
