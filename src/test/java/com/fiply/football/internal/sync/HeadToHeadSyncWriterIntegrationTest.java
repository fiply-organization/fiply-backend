package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.HeadToHeadPairRepository;
import com.fiply.football.internal.domain.HeadToHeadRepository;
import com.fiply.football.internal.domain.TeamPair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class HeadToHeadSyncWriterIntegrationTest {

    private static final TeamPair PAIR = TeamPair.of(990302L, 990301L);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-14T12:00:00Z");

    @Autowired
    HeadToHeadSyncWriter writer;

    @Autowired
    HeadToHeadRepository matchRepository;

    @Autowired
    HeadToHeadPairRepository pairRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from head_to_head_matches where fixture_api_id between 990300 and 990399");
        jdbcTemplate.update("delete from head_to_head_pairs where team_low_api_id = ?", PAIR.lowApiId());
    }

    private static FixtureDto meeting(long apiId, String leagueName, long homeApiId, long awayApiId,
                                      int goalsHome, int goalsAway, String day) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId, null, null, OffsetDateTime.parse(day + "T18:00:00Z"), null, null, null,
                        new FixtureDto.Status("Match Finished", "FT", 90, null)),
                new LeagueRef(140L, leagueName, null, "https://media.api-sports.io/football/leagues/140.png",
                        null, 2025, null),
                new FixtureDto.Teams(new FixtureDto.Team(homeApiId, "home", null, null),
                        new FixtureDto.Team(awayApiId, "away", null, null)),
                new GoalsDto(goalsHome, goalsAway),
                null);
    }

    @Test
    void aSecondFetchReplacesThePairsMeetingsInsteadOfTrippingOnThem() {
        List<FixtureDto> first = List.of(
                meeting(990311L, "La Liga", 990301L, 990302L, 2, 1, "2025-10-26"),
                meeting(990312L, "Friendlies Clubs", 990302L, 990301L, 0, 0, "2025-07-30"),
                meeting(990313L, "Copa del Rey", 990302L, 990301L, 3, 2, "2025-04-26"));
        assertThat(writer.replaceMeetings(PAIR, first, NOW)).isEqualTo(2);

        List<FixtureDto> second = List.of(
                meeting(990314L, "La Liga", 990302L, 990301L, 1, 1, "2026-05-11"),
                meeting(990311L, "La Liga", 990301L, 990302L, 2, 1, "2025-10-26"),
                meeting(990313L, "Copa del Rey", 990302L, 990301L, 3, 2, "2025-04-26"));
        assertThat(writer.replaceMeetings(PAIR, second, NOW.plusDays(8))).isEqualTo(3);

        assertThat(matchRepository.findMeetings(PAIR.lowApiId(), PAIR.highApiId(), NOW, Limit.of(5)))
                .extracting(match -> match.getFixtureApiId())
                .containsExactly(990314L, 990311L, 990313L);
        assertThat(matchRepository.findMeetings(PAIR.lowApiId(), PAIR.highApiId(), NOW, Limit.of(5)))
                .extracting(match -> match.getLeagueLogo())
                .containsOnly("https://media.api-sports.io/football/leagues/140.png");
        assertThat(pairRepository.findByTeams(PAIR)).get()
                .satisfies(pair -> assertThat(pair.getSyncedAt()).isAtSameInstantAs(NOW.plusDays(8)));
    }
}
