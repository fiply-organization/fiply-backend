package com.fiply.football.internal.mapper;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.FixtureEventDto;
import com.fiply.football.internal.client.dto.league.LeagueDto;
import com.fiply.football.internal.client.dto.player.SquadDto;
import com.fiply.football.internal.client.dto.team.TeamDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEvent;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class MapperSamplesTest {

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .build();

    private final LeagueMapper leagueMapper = new LeagueMapper();
    private final SeasonMapper seasonMapper = new SeasonMapper();
    private final TeamMapper teamMapper = new TeamMapper();
    private final PlayerMapper playerMapper = new PlayerMapper();
    private final FixtureMapper fixtureMapper = new FixtureMapper();
    private final FixtureEventMapper fixtureEventMapper = new FixtureEventMapper();

    private <T> T readSample(String resource, TypeReference<T> type) throws IOException {
        try (InputStream input = getClass().getResourceAsStream("/apifootball/" + resource)) {
            return objectMapper.readValue(input, type);
        }
    }

    @Test
    void leagueSample_parsesAndMapsToEntities() throws IOException {
        ApiResponse<List<LeagueDto>> response = readSample("leagues.json", new TypeReference<>() {
        });

        LeagueDto dto = response.response().getFirst();
        League league = leagueMapper.toEntity(dto);

        assertThat(league.getApiId()).isEqualTo(1001L);
        assertThat(league.getName()).isEqualTo("Mock Premier League");
        assertThat(league.getCountryName()).isEqualTo("Mockland");
        assertThat(league.getCountryCode()).isEqualTo("ML");

        Season current = seasonMapper.toEntity(league, dto.seasons().get(1));
        assertThat(current.getYear()).isEqualTo(2026);
        assertThat(current.isCurrent()).isTrue();
        assertThat(current.getStartDate()).isEqualTo(LocalDate.of(2026, 1, 1));
    }

    @Test
    void seasonSample_carriesTheProviderCoverageInsteadOfDroppingIt() throws IOException {
        ApiResponse<List<LeagueDto>> response = readSample("leagues.json", new TypeReference<>() {
        });
        LeagueDto dto = response.response().getFirst();
        League league = leagueMapper.toEntity(dto);

        Season current = seasonMapper.toEntity(league, dto.seasons().get(1));

        assertThat(current.isCoversLineups()).isFalse();
        assertThat(current.isCoversFixtureStatistics()).isTrue();
        assertThat(current.isCoversStandings()).isTrue();
        assertThat(current.isCoversPlayers()).isTrue();
        assertThat(current.isCoversPredictions()).isTrue();
    }

    @Test
    void seasonWithoutACoverageBlockIsAssumedCovered() throws IOException {
        ApiResponse<List<LeagueDto>> response = readSample("leagues.json", new TypeReference<>() {
        });
        LeagueDto dto = response.response().getFirst();
        League league = leagueMapper.toEntity(dto);

        Season previous = seasonMapper.toEntity(league, dto.seasons().getFirst());

        assertThat(previous.isCoversLineups()).isTrue();
        assertThat(previous.isCoversStandings()).isTrue();
    }

    @Test
    void teamSample_parsesAndMapsToEntities() throws IOException {
        ApiResponse<List<TeamDto>> response = readSample("teams.json", new TypeReference<>() {
        });

        assertThat(response.response()).hasSize(2);
        Team team = teamMapper.toEntity(response.response().getFirst());
        assertThat(team.getApiId()).isEqualTo(2001L);
        assertThat(team.getName()).isEqualTo("Mock United");
        assertThat(team.getCode()).isEqualTo("MCU");
        assertThat(team.getNational()).as("the provider says it is a club").isFalse();
    }

    @Test
    void squadSample_parsesAndMapsPlayers() throws IOException {
        ApiResponse<List<SquadDto>> response = readSample("squads.json", new TypeReference<>() {
        });

        SquadDto squad = response.response().getFirst();
        assertThat(squad.team().id()).isEqualTo(2001L);
        assertThat(squad.players()).hasSize(3);

        Team team = Team.fromApi(2001L, "Mock United", "MCU", null, null);
        Player striker = playerMapper.toEntity(squad.players().get(2), team);
        assertThat(striker.getApiId()).isEqualTo(4003L);
        assertThat(striker.getPosition()).isEqualTo("Attacker");
        assertThat(striker.getShirtNumber()).isEqualTo(9);
        assertThat(striker.getTeam()).isSameAs(team);
    }

    @Test
    void fixtureSample_parsesAndMapsWithNormalizedStatus() throws IOException {
        ApiResponse<List<FixtureDto>> response = readSample("fixtures.json", new TypeReference<>() {
        });

        FixtureDto dto = response.response().getFirst();
        League league = League.fromApi(1001L, "Mock Premier League", "League", null, "Mockland", "ML", null);
        Season season = Season.fromApi(league, 2026, null, null, true);
        Team home = Team.fromApi(2001L, "Mock United", "MCU", null, null);
        Team away = Team.fromApi(2002L, "Mock City", "MCC", null, null);

        Fixture fixture = fixtureMapper.toEntity(dto, season, home, away);

        assertThat(fixture.getApiId()).isEqualTo(9001L);
        assertThat(fixture.getKickoffAt()).isEqualTo(OffsetDateTime.parse("2026-07-05T14:00:00+00:00"));
        assertThat(fixture.getApiStatus()).isEqualTo("FT");
        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.FINISHED);
        assertThat(fixture.getGoalsHome()).isEqualTo(2);
        assertThat(fixture.getGoalsAway()).isEqualTo(1);
        assertThat(fixture.getFulltimeHome()).isEqualTo(2);
        assertThat(fixture.getFulltimeAway()).isEqualTo(1);
        assertThat(fixture.getRound()).isEqualTo("Regular Season - 5");
    }

    @Test
    void eventsSample_parsesAndClassifiesScoringGoals() throws IOException {
        ApiResponse<List<FixtureEventDto>> response = readSample("events.json", new TypeReference<>() {
        });

        League league = League.fromApi(1001L, "Mock Premier League", "League", null, "Mockland", "ML", null);
        Season season = Season.fromApi(league, 2026, null, null, true);
        Team home = Team.fromApi(2001L, "Mock United", "MCU", null, null);
        Team away = Team.fromApi(2002L, "Mock City", "MCC", null, null);
        Fixture fixture = Fixture.fromApi(9001L, season, home, away, OffsetDateTime.now(), null);

        List<FixtureEvent> events = response.response().stream()
                .map(dto -> fixtureEventMapper.toEntity(dto, fixture))
                .flatMap(Optional::stream)
                .toList();

        assertThat(events).hasSize(6);
        assertThat(events.stream().filter(FixtureEvent::isScoringGoal))
                .as("the own goal and the shootout conversion are both excluded")
                .extracting(FixtureEvent::getPlayerApiId)
                .containsExactlyInAnyOrder(4003L, 4102L);
        assertThat(events.stream().filter(FixtureEvent::isCard)).hasSize(1);
        assertThat(events.stream().filter(FixtureEvent::isShootout)).hasSize(1);

        FixtureEvent firstGoal = events.getFirst();
        assertThat(firstGoal.getAssistPlayerApiId()).isEqualTo(4002L);
        assertThat(firstGoal.getMinute()).isEqualTo(12);
    }
}
