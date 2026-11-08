package com.fiply.predictions.internal;

import com.fiply.predictions.PlayerTallyApi;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.domain.UserTally;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.CountedSeason;
import com.fiply.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class PlayerTallyApiImpl implements PlayerTallyApi {

    private final UserPredictionRepository repository;
    private final CompetitionPort competitionPort;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public Map<UUID, Tally> lifetime(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return toMap(repository.tallyLifetime(userIds));
    }

    @Override
    public Map<UUID, Tally> inSeasons(Collection<UUID> userIds, Collection<CountedSeason> seasons) {
        Map<UUID, Tally> totals = new HashMap<>();
        tallyPerSeason(userIds, seasons).forEach((userId, perSeason) -> perSeason.values().forEach(tally ->
                totals.merge(userId, tally, (left, right) ->
                        new Tally(left.points() + right.points(), left.possible() + right.possible()))));
        return totals;
    }

    @Override
    public Map<UUID, Map<CountedSeason, Long>> pointsPerSeason(Collection<UUID> userIds,
                                                               Collection<CountedSeason> seasons) {
        Map<UUID, Map<CountedSeason, Long>> points = new HashMap<>();
        tallyPerSeason(userIds, seasons).forEach((userId, perSeason) -> perSeason.forEach((season, tally) ->
                points.computeIfAbsent(userId, user -> new HashMap<>()).put(season, tally.points())));
        return points;
    }

    private Map<UUID, Map<CountedSeason, Tally>> tallyPerSeason(Collection<UUID> userIds,
                                                                Collection<CountedSeason> seasons) {
        if (userIds.isEmpty() || seasons.isEmpty()) {
            return Map.of();
        }
        List<CountedSeason> windows = seasons.stream().distinct().toList();
        Map<CompetitionSeason, Optional<CompetitionPort.SeasonView>> views = new HashMap<>();
        List<Object> args = new ArrayList<>();
        for (int index = 0; index < windows.size(); index++) {
            CountedSeason window = windows.get(index);
            CompetitionSeason season = window.season();
            Optional<CompetitionPort.SeasonView> view = views.computeIfAbsent(season,
                    key -> competitionPort.season(key.leagueApiId(), key.seasonYear()));
            args.addAll(List.of(index, season.leagueApiId(), season.seasonYear(), window.countedFrom(),
                    String.join(",", marketsOpenAt(window.countedFrom(), view))));
        }
        args.addAll(userIds);
        String sql = """
                with windows (idx, league_api_id, season_year, counted_from, open_markets) as (values %s)
                select p.user_id, w.idx,
                       coalesce(sum(p.global_points), 0) as points,
                       coalesce(sum(case when p.result in ('WON', 'LOST') then p.max_points else 0 end), 0)
                           as possible
                from user_predictions p
                join windows w on w.league_api_id = coalesce(p.fixture_league_api_id, p.league_api_id)
                              and w.season_year = coalesce(p.fixture_season_year, p.season_year)
                where p.user_id in (%s)
                  and p.settled_at is not null
                  and (p.kickoff_at >= w.counted_from
                       or p.market_type = any(string_to_array(w.open_markets, ',')))
                group by p.user_id, w.idx
                """.formatted(
                String.join(", ", Collections.nCopies(windows.size(),
                        "(cast(? as int), cast(? as bigint), cast(? as int), cast(? as timestamptz), cast(? as text))")),
                String.join(", ", Collections.nCopies(userIds.size(), "?")));
        Map<UUID, Map<CountedSeason, Tally>> tallies = new HashMap<>();
        jdbcTemplate.query(sql, row -> {
            tallies.computeIfAbsent(row.getObject("user_id", UUID.class), user -> new HashMap<>())
                    .put(windows.get(row.getInt("idx")), new Tally(row.getLong("points"), row.getLong("possible")));
        }, args.toArray());
        return tallies;
    }

    private static List<String> marketsOpenAt(OffsetDateTime countedFrom, Optional<CompetitionPort.SeasonView> view) {
        return Arrays.stream(SeasonMarketType.values())
                .filter(type -> view.map(season -> SeasonMarketAvailability.deadlineFor(type, season))
                        .map(countedFrom::isBefore)
                        .orElse(true))
                .map(Enum::name)
                .toList();
    }

    private static Map<UUID, Tally> toMap(List<UserTally> tallies) {
        return tallies.stream()
                .collect(Collectors.toUnmodifiableMap(UserTally::userId,
                        tally -> new Tally(tally.points(), tally.possible())));
    }
}
