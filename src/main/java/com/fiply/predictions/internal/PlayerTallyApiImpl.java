package com.fiply.predictions.internal;

import com.fiply.predictions.PlayerTallyApi;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.domain.UserSeasonPoints;
import com.fiply.predictions.internal.domain.UserTally;
import com.fiply.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class PlayerTallyApiImpl implements PlayerTallyApi {

    private final UserPredictionRepository repository;

    @Override
    public Map<UUID, Tally> lifetime(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return toMap(repository.tallyLifetime(userIds));
    }

    @Override
    public Map<UUID, Tally> inSeasons(Collection<UUID> userIds, Collection<CompetitionSeason> seasons) {
        if (userIds.isEmpty() || seasons.isEmpty()) {
            return Map.of();
        }
        return toMap(repository.tallySeasons(userIds, keysOf(seasons)));
    }

    @Override
    public Map<UUID, Map<CompetitionSeason, Long>> pointsPerSeason(Collection<UUID> userIds,
                                                                   Collection<CompetitionSeason> seasons) {
        if (userIds.isEmpty() || seasons.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Map<CompetitionSeason, Long>> points = new HashMap<>();
        for (UserSeasonPoints row : repository.sumPointsPerSeason(userIds, keysOf(seasons))) {
            points.computeIfAbsent(row.userId(), user -> new HashMap<>())
                    .put(new CompetitionSeason(row.leagueApiId(), row.seasonYear()), row.points());
        }
        return points;
    }

    private static List<String> keysOf(Collection<CompetitionSeason> seasons) {
        return seasons.stream()
                .map(season -> season.leagueApiId() + ":" + season.seasonYear())
                .distinct()
                .toList();
    }

    private static Map<UUID, Tally> toMap(List<UserTally> tallies) {
        return tallies.stream()
                .collect(Collectors.toUnmodifiableMap(UserTally::userId,
                        tally -> new Tally(tally.points(), tally.possible())));
    }
}
