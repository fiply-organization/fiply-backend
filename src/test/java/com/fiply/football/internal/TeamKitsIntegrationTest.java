package com.fiply.football.internal;

import com.fiply.IntegrationTest;
import com.fiply.football.CandidateRef;
import com.fiply.football.CompetitionLeaders;
import com.fiply.football.FixtureLineups;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@IntegrationTest
class TeamKitsIntegrationTest {

    private static final long LEAGUE = 990501L;
    private static final long CLUB = 990501L;
    private static final long RIVAL = 990502L;
    private static final long NATION = 990503L;
    private static final long NO_KIT = 990504L;
    private static final long STRIKER = 990511L;
    private static final long KEEPER = 990512L;

    @Autowired
    FootballApi footballApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void givenTeamsWithDefaultKits() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (990501, 990501, 'Kit Defaults League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current)
                overriding system value values (990501, 990501, 2026, date '2026-08-01', date '2027-05-31', true)
                on conflict (id) do nothing
                """);
        for (long team : List.of(CLUB, RIVAL, NATION, NO_KIT)) {
            jdbcTemplate.update("""
                    insert into teams (id, api_id, name, national)
                    overriding system value values (?, ?, ?, ?)
                    on conflict (id) do nothing
                    """, team, team, "Team " + team, team == NATION);
        }
        kit(CLUB, 2026, "HOME", "e10000", "ffffff", "ffffff", "e859f6", "e859f6", "000000");
        kit(CLUB, 2026, "AWAY", "0d1b5c", "0d1b5c", null, null, null, null);
        kit(CLUB, 2025, "AWAY", "ffff00", "ffff00", "000000", null, null, null);
        kit(RIVAL, 2024, "AWAY", "00842c", "00842c", "ffffff", "ffb900", "ffb900", "000000");
        jdbcTemplate.update("""
                insert into players (id, api_id, name, position)
                overriding system value values (990511, 990511, 'Kit Striker', 'Attacker'),
                                               (990512, 990512, 'Kit Keeper', 'Goalkeeper')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into squad_members (team_id, player_id, shirt_number)
                values (990501, 990511, 9), (990503, 990511, 10), (990502, 990512, 1)
                on conflict do nothing
                """);
        jdbcTemplate.update("""
                insert into player_statistics (season_id, team_id, player_id, position, minutes, goals, assists,
                                               clean_sheets, updated_at)
                values (990501, 990501, 990511, 'Attacker', 900, 7, 2, 0, now())
                on conflict do nothing
                """);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from player_statistics where season_id = 990501");
        jdbcTemplate.update("delete from squad_members where team_id between 990501 and 990504");
        jdbcTemplate.update("""
                delete from fixture_lineup_players
                where lineup_id in (select id from fixture_lineups where fixture_id between 990501 and 990509)
                """);
        jdbcTemplate.update("delete from fixture_lineups where fixture_id between 990501 and 990509");
        jdbcTemplate.update("delete from fixtures where id between 990501 and 990509");
        jdbcTemplate.update("delete from team_season_kits where team_id between 990501 and 990504");
        jdbcTemplate.update("delete from players where id between 990511 and 990512");
        jdbcTemplate.update("delete from teams where id between 990501 and 990504");
        jdbcTemplate.update("delete from seasons where id = 990501");
        jdbcTemplate.update("delete from leagues where id = 990501");
    }

    private void kit(long team, int year, String side, String shirt, String border, String number,
                     String keeperShirt, String keeperBorder, String keeperNumber) {
        jdbcTemplate.update("""
                insert into team_season_kits (team_id, season_year, kit, outfield_primary_color,
                                              outfield_secondary_color, outfield_number_color,
                                              goalkeeper_primary_color, goalkeeper_secondary_color,
                                              goalkeeper_number_color)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict do nothing
                """, team, year, side, shirt, border, number, keeperShirt, keeperBorder, keeperNumber);
    }

    private void fixture(long id, long home, long away) {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status,
                                      status, created_at, updated_at)
                overriding system value values (?, ?, 990501, ?, ?, now() + interval '1 day', 'NS', 'UPCOMING',
                                                now(), now())
                on conflict (id) do nothing
                """, id, id, home, away);
    }

    private void wore(long fixture, long team, int shirtNumber, String kickoff) {
        fixture(fixture, CLUB, RIVAL);
        jdbcTemplate.update("update fixtures set kickoff_at = cast(? as timestamptz) where id = ?", kickoff, fixture);
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, updated_at) values (?, ?, now())
                """, fixture, team);
        jdbcTemplate.update("""
                insert into fixture_lineup_players (lineup_id, player_api_id, player_name, shirt_number, starter)
                select id, 990511, 'Kit Striker', ?, true from fixture_lineups where fixture_id = ?
                """, shirtNumber, fixture);
    }

    private static FixtureLineups.Kit kit(String shirt, String number, String border,
                                          String keeperShirt, String keeperNumber, String keeperBorder) {
        return new FixtureLineups.Kit(
                new FixtureLineups.KitColors(shirt, number, border),
                keeperShirt == null ? null : new FixtureLineups.KitColors(keeperShirt, keeperNumber, keeperBorder));
    }

    @Test
    void beforeTheLineUpsEachSideWearsItsDefaultKitForTheSeason() {
        fixture(990501L, CLUB, RIVAL);

        FixtureLineups lineups = footballApi.fixtureLineups(990501L).orElseThrow();

        assertThat(lineups.available()).isFalse();
        assertThat(lineups.home().kit())
                .isEqualTo(kit("#E10000", "#FFFFFF", "#FFFFFF", "#E859F6", "#000000", "#E859F6"));
        assertThat(lineups.away().kit())
                .as("the rival only has a 2024 away kit, and an older default still beats none")
                .isEqualTo(kit("#00842C", "#FFFFFF", "#00842C", "#FFB900", "#000000", "#FFB900"));
    }

    @Test
    void theAwaySideWearsItsHomeKitWhenItDoesNotClash() {
        fixture(990502L, RIVAL, CLUB);

        FixtureLineups lineups = footballApi.fixtureLineups(990502L).orElseThrow();

        assertThat(lineups.away().kit())
                .as("red stands clear of the rival's green, so the away side keeps its home kit")
                .isEqualTo(kit("#E10000", "#FFFFFF", "#FFFFFF", "#E859F6", "#000000", "#E859F6"));
    }

    @Test
    void theAwaySideTakesThisSeasonsAwayKitAndAMissingNumberContrastsWithTheShirt() {
        kit(RIVAL, 2026, "HOME", "c80000", "c80000", null, null, null, null);
        fixture(990502L, RIVAL, CLUB);

        FixtureLineups lineups = footballApi.fixtureLineups(990502L).orElseThrow();

        assertThat(lineups.away().kit())
                .as("2026 wins over the yellow 2025 away kit; with no number anywhere, the light one reads on navy")
                .isEqualTo(new FixtureLineups.Kit(new FixtureLineups.KitColors("#0D1B5C", "#FAFAFA", "#0D1B5C"), null));
    }

    @Test
    void theProvidersMatchColoursWinAndTheDefaultOnlyFillsWhatIsMissing() {
        fixture(990503L, CLUB, RIVAL);
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, outfield_shirt_color, outfield_number_color,
                                             outfield_border_color, kit_checked_at, updated_at)
                values (990503, 990501, '#6CABDD', '#FFFFFF', '#6CABDD', now(), now())
                """);

        FixtureLineups lineups = footballApi.fixtureLineups(990503L).orElseThrow();

        assertThat(lineups.home().kit())
                .as("the provider sent the outfield set only, so the goalkeeper comes from the default kit")
                .isEqualTo(kit("#6CABDD", "#FFFFFF", "#6CABDD", "#E859F6", "#000000", "#E859F6"));
    }

    @Test
    void theMatchSquadCarriesEachTeamsKitOfThisMatchAndATeamWithOneKitWearsItOnBothSides() {
        fixture(990504L, RIVAL, CLUB);

        assertThat(footballApi.fixtureSquads(990504L).orElseThrow())
                .extracting(PlayerCandidate::apiId, PlayerCandidate::shirtNumber, candidate -> candidate.kit().outfield().shirt())
                .containsExactlyInAnyOrder(
                        tuple(STRIKER, 9, "#E10000"),
                        tuple(KEEPER, 1, "#00842C"));
    }

    @Test
    void aTeamWithoutAnyColoursHasNoKit() {
        fixture(990505L, NO_KIT, NATION);

        FixtureLineups lineups = footballApi.fixtureLineups(990505L).orElseThrow();

        assertThat(lineups.home().kit()).isNull();
        assertThat(lineups.away().kit()).isNull();
    }

    @Test
    void whenNeitherAwaySideKitStandsClearOfTheHomeNavyTheHomeSideChanges() {
        kit(NATION, 2026, "HOME", "18345e", "18345e", null, null, null, null);
        kit(NATION, 2026, "AWAY", "ffffff", "ffffff", null, null, null, null);
        kit(NO_KIT, 2026, "HOME", "282e60", "282e60", null, null, null, null);
        kit(NO_KIT, 2026, "AWAY", "000000", "000000", null, null, null, null);
        fixture(990506L, NATION, NO_KIT);

        FixtureLineups lineups = footballApi.fixtureLineups(990506L).orElseThrow();

        assertThat(lineups.away().kit().outfield().shirt())
                .as("both away-side kits are dark like the home navy, so the away team keeps its home kit")
                .isEqualTo("#282E60");
        assertThat(lineups.home().kit().outfield().shirt())
                .as("and the home team wears its other kit instead")
                .isEqualTo("#FFFFFF");
        assertThat(footballApi.fixtureSquads(990506L).orElseThrow())
                .as("the squad wears the same kits as the line-ups")
                .extracting(PlayerCandidate::apiId, candidate -> candidate.kit().outfield().shirt())
                .containsExactly(tuple(STRIKER, "#FFFFFF"));
    }

    @Test
    void theAwayTeamSwitchesToItsOtherKitWhenThatAloneSettlesTheClash() {
        kit(NATION, 2026, "HOME", "e41e2c", "e41e2c", null, null, null, null);
        kit(NO_KIT, 2026, "HOME", "ffffff", "ffffff", null, null, null, null);
        kit(NO_KIT, 2026, "AWAY", "c8102e", "c8102e", null, null, null, null);
        fixture(990507L, NATION, NO_KIT);

        FixtureLineups lineups = footballApi.fixtureLineups(990507L).orElseThrow();

        assertThat(lineups.home().kit().outfield().shirt()).isEqualTo("#E41E2C");
        assertThat(lineups.away().kit().outfield().shirt()).isEqualTo("#FFFFFF");
    }

    @Test
    void twoRedsTheChartCouldTellApartStillCountAsAClash() {
        kit(NATION, 2026, "HOME", "c21522", "c21522", null, null, null, null);
        kit(NO_KIT, 2026, "HOME", "fe080a", "fe080a", null, null, null, null);
        kit(NO_KIT, 2026, "AWAY", "f7f7f7", "f7f7f7", null, null, null, null);
        fixture(990507L, NATION, NO_KIT);

        FixtureLineups lineups = footballApi.fixtureLineups(990507L).orElseThrow();

        assertThat(lineups.home().kit().outfield().shirt()).isEqualTo("#C21522");
        assertThat(lineups.away().kit().outfield().shirt()).isEqualTo("#F7F7F7");
    }

    @Test
    void theProvidersMatchColoursAreNeverSwappedEvenWhenTheyClash() {
        kit(NATION, 2026, "AWAY", "ffffff", "ffffff", null, null, null, null);
        kit(NO_KIT, 2026, "HOME", "ffffff", "ffffff", null, null, null, null);
        fixture(990508L, NATION, NO_KIT);
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, outfield_shirt_color, outfield_number_color,
                                             outfield_border_color, kit_checked_at, updated_at)
                values (990508, 990503, '#DA291C', '#FFFFFF', '#DA291C', now(), now()),
                       (990508, 990504, '#C8102E', '#FFFFFF', '#C8102E', now(), now())
                """);

        FixtureLineups lineups = footballApi.fixtureLineups(990508L).orElseThrow();

        assertThat(lineups.home().kit().outfield().shirt()).isEqualTo("#DA291C");
        assertThat(lineups.away().kit().outfield().shirt()).isEqualTo("#C8102E");
    }

    @Test
    void aTeamWithoutTheProvidersColoursChangesKitAroundTheOneThatHasThem() {
        kit(NATION, 2026, "HOME", "e41e2c", "e41e2c", null, null, null, null);
        kit(NO_KIT, 2026, "HOME", "ffffff", "ffffff", null, null, null, null);
        kit(NO_KIT, 2026, "AWAY", "c8102e", "c8102e", null, null, null, null);
        fixture(990509L, NATION, NO_KIT);
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, outfield_shirt_color, outfield_number_color,
                                             outfield_border_color, kit_checked_at, updated_at)
                values (990509, 990503, '#DA291C', '#FFFFFF', '#DA291C', now(), now())
                """);

        FixtureLineups lineups = footballApi.fixtureLineups(990509L).orElseThrow();

        assertThat(lineups.home().kit().outfield().shirt()).isEqualTo("#DA291C");
        assertThat(lineups.away().kit().outfield().shirt()).isEqualTo("#FFFFFF");
    }

    @Test
    void theCompetitionPickerShowsTheClubNumberAndTheClubsHomeKit() {
        List<PlayerCandidate> picker = footballApi.competitionPlayers(LEAGUE, null, SeasonMarketType.TOP_SCORER);

        assertThat(picker).extracting(PlayerCandidate::apiId).containsExactly(STRIKER);
        PlayerCandidate striker = picker.getFirst();
        assertThat(striker.shirtNumber())
                .as("he wears 10 for his country; this league is his club's, so the picker shows 9")
                .isEqualTo(9);
        assertThat(striker.kit().outfield().shirt()).isEqualTo("#E10000");
    }

    @Test
    void aLeaderCarriesHisClubsHomeKit() {
        CompetitionLeaders leaders = footballApi.competitionLeaders(LEAGUE, null);

        assertThat(leaders.topScorers()).extracting(CompetitionLeaders.PlayerLeader::apiId).containsExactly(STRIKER);
        assertThat(leaders.topScorers().getFirst().kit())
                .isEqualTo(kit("#E10000", "#FFFFFF", "#FFFFFF", "#E859F6", "#000000", "#E859F6"));
        assertThat(leaders.topScorers().getFirst().shirtNumber()).isEqualTo(9);
    }

    @Test
    void aPlayerWhoChangedClubsThisSeasonStandsByTheClubHePlaysForNowWithItsNumberAndKit() {
        jdbcTemplate.update("delete from squad_members where team_id = 990501 and player_id = 990511");
        jdbcTemplate.update("insert into squad_members (team_id, player_id, shirt_number) values (990502, 990511, 22)");
        jdbcTemplate.update("""
                insert into player_statistics (season_id, team_id, player_id, position, minutes, goals, assists,
                                               clean_sheets, updated_at)
                values (990501, 990502, 990511, 'Attacker', 340, 3, 0, 0, now())
                """);

        CompetitionLeaders.PlayerLeader leader = footballApi.competitionLeaders(LEAGUE, null).topScorers().getFirst();
        PlayerCandidate candidate = footballApi.competitionPlayers(LEAGUE, null, SeasonMarketType.TOP_SCORER)
                .getFirst();

        assertThat(leader.value()).as("his goals for both clubs still add up").isEqualTo(10);
        assertThat(leader.team().apiId()).as("7 goals came for the old club, but he plays for the rival now")
                .isEqualTo(RIVAL);
        assertThat(leader.shirtNumber()).isEqualTo(22);
        assertThat(leader.kit().outfield().shirt()).isEqualTo("#00842C");
        assertThat(candidate.teamApiId()).isEqualTo(RIVAL);
        assertThat(candidate.shirtNumber()).isEqualTo(22);
    }

    @Test
    void aNumberTheSquadsDoNotKnowComesFromHisLatestLineUpForThatTeam() {
        jdbcTemplate.update("delete from squad_members where team_id = 990501 and player_id = 990511");
        wore(990506L, CLUB, 11, "2026-08-10T18:00:00Z");
        wore(990507L, CLUB, 14, "2026-09-10T18:00:00Z");
        wore(990508L, NATION, 10, "2026-10-10T18:00:00Z");

        CompetitionLeaders.PlayerLeader leader = footballApi.competitionLeaders(LEAGUE, null).topScorers().getFirst();

        assertThat(leader.team().apiId()).as("his only squad is his country's, which has no figures here")
                .isEqualTo(CLUB);
        assertThat(leader.shirtNumber()).as("the 14 of his latest match for the club, not the country's 10")
                .isEqualTo(14);
    }

    @Test
    void aPlayerNamedInACompetitionWearsTheKitOfHisTeamThereWhateverTheNightlySyncLeftInPlayers() {
        jdbcTemplate.update("update players set team_id = ? where id = 990511", NATION);

        Map<Long, CandidateRef> players = footballApi.playerRefs(LEAGUE, List.of(STRIKER, KEEPER));

        assertThat(players.get(STRIKER).shirtNumber()).as("his club's 9, not his country's 10").isEqualTo(9);
        assertThat(players.get(STRIKER).kit().outfield().shirt()).isEqualTo("#E10000");
        assertThat(players.get(KEEPER).shirtNumber()).as("no club known, but he is in one squad only")
                .isEqualTo(1);
        assertThat(players.get(KEEPER).kit()).isNull();
        CandidateRef club = footballApi.teamRefs(List.of(CLUB)).get(CLUB);
        assertThat(club.shirtNumber()).isNull();
        assertThat(club.kit()).isNull();
    }
}
