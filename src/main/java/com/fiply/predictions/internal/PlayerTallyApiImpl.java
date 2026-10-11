package com.fiply.predictions.internal;

import com.fiply.predictions.PlayerTallyApi;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.domain.UserTally;
import com.fiply.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class PlayerTallyApiImpl implements PlayerTallyApi {

    private static final OffsetDateTime UNUSED = OffsetDateTime.of(1970, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);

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
        return seasonal(userIds, seasons, true, UNUSED);
    }

    @Override
    public Map<UUID, Tally> inSeasonsSettledBefore(Collection<UUID> userIds, Collection<CompetitionSeason> seasons,
                                                   Instant settledBefore) {
        return seasonal(userIds, seasons, false, settledBefore.atOffset(ZoneOffset.UTC));
    }

    private Map<UUID, Tally> seasonal(Collection<UUID> userIds, Collection<CompetitionSeason> seasons,
                                      boolean allTime, OffsetDateTime settledBefore) {
        if (userIds.isEmpty() || seasons.isEmpty()) {
            return Map.of();
        }
        List<String> keys = seasons.stream()
                .map(season -> season.leagueApiId() + ":" + season.seasonYear())
                .distinct()
                .toList();
        return toMap(repository.tallySeasons(userIds, keys, allTime, settledBefore));
    }

    private static Map<UUID, Tally> toMap(List<UserTally> tallies) {
        return tallies.stream()
                .collect(Collectors.toUnmodifiableMap(UserTally::userId,
                        tally -> new Tally(tally.points(), tally.possible())));
    }
}
