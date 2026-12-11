package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.domain.PlayerRankSeason;
import com.fiply.ranks.internal.domain.PlayerRankSeasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class RankPlacement {

    private final PlayerRankSeasonRepository playerSeasons;
    private final RankCalendar calendar;
    private final RankEngine engine;

    int betsToFirstRank(UUID userId, String sport, RankSeason season) {
        return carriesRankOver(userId, sport, season) ? 1 : engine.minPredictions();
    }

    private boolean carriesRankOver(UUID userId, String sport, RankSeason season) {
        return !season.opensTheYear()
                && playerSeasons.findByUserIdAndSportAndSeasonKey(userId, sport, calendar.previous(season).key())
                .map(PlayerRankSeason::getTier)
                .filter(RankTier::isRanked)
                .isPresent();
    }
}
