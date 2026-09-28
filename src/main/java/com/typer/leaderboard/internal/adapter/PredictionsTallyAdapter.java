package com.typer.leaderboard.internal.adapter;

import com.typer.leaderboard.internal.port.PlayerTallyPort;
import com.typer.predictions.PlayerTallyApi;
import com.typer.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class PredictionsTallyAdapter implements PlayerTallyPort {

    private final PlayerTallyApi playerTallyApi;

    @Override
    public Map<UUID, Tally> lifetime(Collection<UUID> userIds) {
        return convert(playerTallyApi.lifetime(userIds));
    }

    @Override
    public Map<UUID, Tally> inSeasons(Collection<UUID> userIds, Collection<CompetitionSeason> seasons) {
        return convert(playerTallyApi.inSeasons(userIds, seasons));
    }

    @Override
    public Map<UUID, Tally> inSeasonsSettledBefore(Collection<UUID> userIds, Collection<CompetitionSeason> seasons,
                                                   Instant settledBefore) {
        return convert(playerTallyApi.inSeasonsSettledBefore(userIds, seasons, settledBefore));
    }

    private static Map<UUID, Tally> convert(Map<UUID, PlayerTallyApi.Tally> tallies) {
        return tallies.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        entry -> new Tally(entry.getValue().points(), entry.getValue().possible())));
    }
}
