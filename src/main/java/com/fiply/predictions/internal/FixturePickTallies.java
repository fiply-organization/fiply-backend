package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class FixturePickTallies {

    private final UserPredictionRepository repository;
    private final DemoPlayers demoPlayers;

    @Cacheable(cacheNames = PredictionsCacheConfig.PICK_TALLIES, key = "#a0")
    public FixturePickTally of(long fixtureApiId) {
        Collection<UUID> hidden = demoPlayers.leftOutOfCounts();
        return new FixturePickTally(
                repository.countExactScorePicks(fixtureApiId, hidden),
                repository.countPlayerPicks(fixtureApiId, BetType.SCORER, hidden),
                repository.countPlayerPicks(fixtureApiId, BetType.ASSIST, hidden),
                repository.countCardsPicks(fixtureApiId, hidden));
    }
}
