package com.fiply.predictions.internal;

import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.FixturePort;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminPlayerBetService {

    static final String NOBODY = "NOBODY";

    private final JdbcTemplate jdbcTemplate;
    private final FixturePort fixturePort;
    private final CompetitionPort competitionPort;

    @Transactional(readOnly = true)
    public List<AdminPlayerBet> betsOf(UUID userId) {
        List<Row> rows = jdbcTemplate.query("""
                        select id, scope, fixture_api_id, coalesce(fixture_league_api_id, league_api_id) as league_api_id,
                               kickoff_at, season_year, bet_type, market_type, predicted_home_goals,
                               predicted_away_goals, predicted_player_api_id, predicted_team_api_id,
                               predicted_cards_bucket, odd_snapshot, result, outcome, global_points, max_points,
                               created_at, updated_at, settled_at, held_at
                        from user_predictions
                        where user_id = ?
                        order by coalesce(kickoff_at, created_at) desc, fixture_api_id, bet_type, market_type
                        """,
                (row, rowNum) -> new Row(row.getObject("id", UUID.class), row.getString("scope"),
                        row.getObject("fixture_api_id", Long.class), row.getLong("league_api_id"),
                        row.getObject("kickoff_at", OffsetDateTime.class), row.getObject("season_year", Integer.class),
                        row.getString("bet_type"), row.getString("market_type"),
                        row.getObject("predicted_home_goals", Integer.class),
                        row.getObject("predicted_away_goals", Integer.class),
                        row.getObject("predicted_player_api_id", Long.class),
                        row.getObject("predicted_team_api_id", Long.class), row.getString("predicted_cards_bucket"),
                        row.getBigDecimal("odd_snapshot"), row.getString("result"), row.getString("outcome"),
                        row.getInt("global_points"), row.getInt("max_points"),
                        row.getObject("created_at", OffsetDateTime.class),
                        row.getObject("updated_at", OffsetDateTime.class),
                        row.getObject("settled_at", OffsetDateTime.class),
                        row.getObject("held_at", OffsetDateTime.class)),
                userId);
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> fixtureIds = rows.stream().map(Row::fixtureApiId).filter(Objects::nonNull).distinct().toList();
        Map<Long, FixturePort.FixtureListItem> fixtures = fixtureIds.isEmpty() ? Map.of()
                : fixturePort.listFixtures(fixtureIds).stream()
                        .collect(Collectors.toMap(FixturePort.FixtureListItem::apiId, Function.identity(),
                                (first, second) -> first));
        List<Long> matchPlayers = rows.stream()
                .filter(row -> row.fixtureApiId() != null && row.playerApiId() != null)
                .map(Row::playerApiId).distinct().toList();
        Map<Long, String> matchPlayerNames = matchPlayers.isEmpty() ? Map.of()
                : fixturePort.playerNames(fixtureIds, matchPlayers);
        List<Long> teams = rows.stream()
                .filter(row -> row.fixtureApiId() == null && row.teamApiId() != null)
                .map(Row::teamApiId).distinct().toList();
        Map<Long, CompetitionPort.CandidateRef> teamRefs = teams.isEmpty() ? Map.of()
                : competitionPort.teamRefs(teams);
        Map<Long, Map<Long, CompetitionPort.CandidateRef>> seasonPlayers = new HashMap<>();
        rows.stream()
                .filter(row -> row.fixtureApiId() == null && row.playerApiId() != null)
                .collect(Collectors.groupingBy(Row::leagueApiId,
                        Collectors.mapping(Row::playerApiId, Collectors.toSet())))
                .forEach((league, players) -> seasonPlayers.put(league, competitionPort.playerRefs(league, players)));
        return rows.stream().map(row -> {
            FixturePort.FixtureListItem fixture = row.fixtureApiId() == null ? null : fixtures.get(row.fixtureApiId());
            return new AdminPlayerBet(row.id(), row.scope(), row.leagueApiId(), row.fixtureApiId(),
                    fixture == null ? null : fixture.home().name(), fixture == null ? null : fixture.away().name(),
                    row.kickoffAt(), fixture == null ? null : fixture.state().name(),
                    fixture == null ? null : fixture.goalsHome(), fixture == null ? null : fixture.goalsAway(),
                    row.seasonYear(), row.betType(), row.marketType(),
                    pick(row, matchPlayerNames, teamRefs, seasonPlayers.getOrDefault(row.leagueApiId(), Map.of())),
                    row.odd(), row.result(), row.outcome(), row.points(), row.maxPoints(), row.createdAt(),
                    row.updatedAt(), row.settledAt(), row.heldAt());
        }).toList();
    }

    private static String pick(Row row, Map<Long, String> matchPlayerNames,
                               Map<Long, CompetitionPort.CandidateRef> teamRefs,
                               Map<Long, CompetitionPort.CandidateRef> seasonPlayers) {
        if (row.homeGoals() != null && row.awayGoals() != null) {
            return row.homeGoals() + ":" + row.awayGoals();
        }
        if (row.cardsBucket() != null) {
            return row.cardsBucket();
        }
        if (row.fixtureApiId() != null) {
            return row.playerApiId() == null ? NOBODY
                    : matchPlayerNames.getOrDefault(row.playerApiId(), "#" + row.playerApiId());
        }
        if (row.teamApiId() != null) {
            CompetitionPort.CandidateRef team = teamRefs.get(row.teamApiId());
            return team == null ? "#" + row.teamApiId() : team.name();
        }
        if (row.playerApiId() != null) {
            CompetitionPort.CandidateRef player = seasonPlayers.get(row.playerApiId());
            return player == null ? "#" + row.playerApiId() : player.name();
        }
        return NOBODY;
    }

    private record Row(UUID id, String scope, Long fixtureApiId, long leagueApiId, OffsetDateTime kickoffAt,
                       Integer seasonYear, String betType, String marketType, Integer homeGoals, Integer awayGoals,
                       Long playerApiId, Long teamApiId, String cardsBucket, BigDecimal odd, String result,
                       String outcome, int points, int maxPoints, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                       OffsetDateTime settledAt, OffsetDateTime heldAt) {
    }
}
