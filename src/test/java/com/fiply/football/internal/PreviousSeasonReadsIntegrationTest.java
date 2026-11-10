package com.fiply.football.internal;

import java.util.List;
import com.fiply.football.SeasonInfo;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.IntegrationTest;
import com.fiply.football.BracketView;
import com.fiply.football.CompetitionInfo;
import com.fiply.football.CompetitionLeaders;
import com.fiply.football.FootballApi;
import com.fiply.football.StandingRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@IntegrationTest
class PreviousSeasonReadsIntegrationTest {

    private static final long LEAGUE = 990601L;
    private static final long CLUB = 990601L;
    private static final long RIVAL = 990602L;
    private static final long STRIKER = 990611L;

    @Autowired
    FootballApi footballApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void givenACurrentSeasonAndTwoPastOnes() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (990601, 990601, 'Past Seasons League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current, history_synced_at)
                overriding system value values
                    (990601, 990601, 2026, date '2026-08-01', date '2027-05-31', true, null),
                    (990602, 990601, 2025, date '2025-08-01', date '2026-05-31', false, now()),
                    (990603, 990601, 2024, date '2024-08-01', date '2025-05-31', false, now())
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into teams (id, api_id, name)
                overriding system value values (990601, 990601, 'Past Club'), (990602, 990602, 'Past Rival')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into players (id, api_id, name, position)
                overriding system value values (990611, 990611, 'Past Striker', 'Attacker')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into squad_members (team_id, player_id, shirt_number) values (990602, 990611, 22)
                on conflict do nothing
                """);
        jdbcTemplate.update("""
                insert into player_statistics (season_id, team_id, player_id, position, minutes, goals, assists,
                                               clean_sheets, updated_at)
                values (990602, 990601, 990611, 'Attacker', 1800, 12, 4, 0, now()),
                       (990602, 990602, 990611, 'Attacker', 300, 1, 0, 0, now()),
                       (990601, 990602, 990611, 'Attacker', 600, 3, 1, 0, now())
                on conflict do nothing
                """);
        jdbcTemplate.update("""
                insert into standings (season_id, team_id, rank, played, win, draw, lose, goals_for, goals_against,
                                       goals_diff, points, zone, updated_at)
                values (990602, 990601, 1, 38, 25, 8, 5, 80, 30, 50, 83, 'CHAMPIONS_LEAGUE', now()),
                       (990602, 990602, 2, 38, 24, 7, 7, 70, 35, 35, 79, 'CHAMPIONS_LEAGUE', now())
                on conflict do nothing
                """);
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status,
                                      status, goals_home, goals_away, created_at, updated_at)
                overriding system value values (990601, 990601, 990602, 990601, 990602,
                                                timestamptz '2026-04-10T18:00:00Z', 'FT', 'FINISHED', 2, 1,
                                                now(), now())
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, updated_at) values (990601, 990601, now())
                on conflict do nothing
                """);
        jdbcTemplate.update("""
                insert into fixture_lineup_players (lineup_id, player_api_id, player_name, shirt_number, starter)
                select id, 990611, 'Past Striker', 11, true from fixture_lineups where fixture_id = 990601
                """);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                delete from fixture_lineup_players
                where lineup_id in (select id from fixture_lineups where fixture_id = 990601)
                """);
        jdbcTemplate.update("delete from fixture_lineups where fixture_id = 990601");
        jdbcTemplate.update("delete from fixtures where id = 990601");
        jdbcTemplate.update("delete from standings where season_id between 990601 and 990603");
        jdbcTemplate.update("delete from player_statistics where season_id between 990601 and 990603");
        jdbcTemplate.update("delete from squad_members where player_id = 990611");
        jdbcTemplate.update("delete from players where id = 990611");
        jdbcTemplate.update("delete from teams where id between 990601 and 990602");
        jdbcTemplate.update("delete from seasons where id between 990601 and 990603");
        jdbcTemplate.update("delete from leagues where id = 990601");
    }

    @Test
    void theCompetitionNamesItsLatestPastSeasonWithHistory() {
        CompetitionInfo competition = footballApi.competitions().stream()
                .filter(info -> info.apiId() == LEAGUE)
                .findFirst()
                .orElseThrow();

        assertThat(competition.seasonYear()).isEqualTo(2026);
        assertThat(competition.previousSeasonYear()).as("2024 has history too, but 2025 is the latest").isEqualTo(2025);
        assertThat(competition.previousSeasonLabel()).isEqualTo("25/26");
    }

    @Test
    void aPastSeasonWithoutHistoryIsNotOffered() {
        jdbcTemplate.update("update seasons set history_synced_at = null where id between 990602 and 990603");

        CompetitionInfo competition = footballApi.competitions().stream()
                .filter(info -> info.apiId() == LEAGUE)
                .findFirst()
                .orElseThrow();

        assertThat(competition.previousSeasonYear()).isNull();
        assertThat(competition.previousSeasonLabel()).isNull();
    }

    @Test
    void theTableOfAPastSeasonIsItsOwn() {
        assertThat(footballApi.standings(LEAGUE, 2025))
                .extracting(row -> row.team().apiId(), StandingRow::points)
                .containsExactly(tuple(CLUB, 83), tuple(RIVAL, 79));
        assertThat(footballApi.standings(LEAGUE, null)).as("the current season has no table yet").isEmpty();
    }

    @Test
    void aPastSeasonLeaderStandsByTheClubHeDidBestForThenWithTheNumberHeWoreThere() {
        CompetitionLeaders.PlayerLeader past = footballApi.competitionLeaders(LEAGUE, 2025).topScorers().getFirst();
        CompetitionLeaders.PlayerLeader now = footballApi.competitionLeaders(LEAGUE, null).topScorers().getFirst();

        assertThat(past.value()).as("his goals for both clubs that season").isEqualTo(13);
        assertThat(past.team().apiId()).as("12 of them for the club he has since left").isEqualTo(CLUB);
        assertThat(past.shirtNumber()).as("the 11 he wore there, not the rival's 22").isEqualTo(11);
        assertThat(now.value()).isEqualTo(3);
        assertThat(now.team().apiId()).isEqualTo(RIVAL);
        assertThat(now.shirtNumber()).isEqualTo(22);
    }

    @Test
    void theBracketOfAPastSeasonCarriesThatSeason() {
        BracketView bracket = footballApi.bracket(LEAGUE, 2025);

        assertThat(bracket.seasonYear()).isEqualTo(2025);
        assertThat(bracket.seasonLabel()).isEqualTo("25/26");
    }

    @Test
    void seasonsReadsExactlyTheAskedPairsInOneCall() {
        assertThat(footballApi.seasons(List.of(
                        new CompetitionSeason(LEAGUE, 2026),
                        new CompetitionSeason(LEAGUE, 2024),
                        new CompetitionSeason(LEAGUE, 2019),
                        new CompetitionSeason(LEAGUE + 1000, 2025))))
                .extracting(SeasonInfo::year)
                .containsExactlyInAnyOrder(2026, 2024);
    }
}
