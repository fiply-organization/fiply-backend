package com.fiply.football.internal;

import com.fiply.football.FixtureResultSnapshot;
import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEvent;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.LeagueRepository;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FootballApiImplResultSnapshotTest {

    private static final long FIXTURE = 1062L;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureEventRepository fixtureEventRepository;

    private final Fixture fixture = fixture();

    private FootballApiImpl api() {
        return new FootballApiImpl(mock(LeagueRepository.class), mock(SeasonRepository.class), fixtureRepository,
                fixtureEventRepository, mock(PlayerRepository.class), mock(StandingRepository.class),
                mock(PlayerStatisticRepository.class), mock(TeamRepository.class),
                mock(CompetitionBracket.class), mock(SeasonOutcomes.class), mock(CompetitionPlayers.class),
                mock(MatchDetails.class), mock(FixtureFormAssembler.class), MediaUrlsTest.passThrough(), null,
                new SeasonLabels(Set.of(1L, 4L, 9L)), "Europe/Warsaw", Set.of());
    }

    private static Fixture fixture() {
        League league = League.fromApi(45L, "FA Cup", "Cup", "logo", "England", "GB", "flag");
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-08-01"), LocalDate.parse("2027-05-30"), true);
        return Fixture.fromApi(FIXTURE, season, Team.fromApi(1L, "Leeds", "LEE", null, null),
                Team.fromApi(2L, "Wolves", "WOL", null, null), OffsetDateTime.parse("2027-01-10T15:00:00Z"), "3rd Round");
    }

    private FixtureResultSnapshot snapshot(int fulltimeHome, int fulltimeAway, FixtureEvent... events) {
        fixture.updateFromApi(fixture.getKickoffAt(), "3rd Round", "FT", FixtureStatus.FINISHED, 90,
                fulltimeHome, fulltimeAway, fulltimeHome, fulltimeAway, null, null, null);
        when(fixtureRepository.findDetailedByApiId(FIXTURE)).thenReturn(Optional.of(fixture));
        when(fixtureEventRepository.findByFixture(fixture)).thenReturn(List.of(events));
        return api().resultSnapshot(FIXTURE).orElseThrow();
    }

    private FixtureEvent goal(int minute, Long scorer, Long assist, String assistName, String detail, String comments) {
        return FixtureEvent.fromApi(fixture, minute, null, 1L, scorer, "Scorer", assist, assistName, "Goal", detail,
                comments);
    }

    @Test
    void goallessMatchHasNeitherScorerNorAssist() {
        FixtureResultSnapshot result = snapshot(0, 0);

        assertThat(result.anyScorerGoal()).isFalse();
        assertThat(result.anyAssistedGoal()).isFalse();
    }

    @Test
    void anOwnGoalIsNoGoalForScorers() {
        FixtureResultSnapshot result = snapshot(1, 0, goal(30, 11L, null, null, "Own Goal", null));

        assertThat(result.anyScorerGoal()).isFalse();
        assertThat(result.anyAssistedGoal()).isFalse();
    }

    @Test
    void aGoalByAnUnrecognisedPlayerStillCounts() {
        FixtureResultSnapshot result = snapshot(1, 0, goal(30, null, null, null, "Normal Goal", null));

        assertThat(result.scorerApiIds()).isEmpty();
        assertThat(result.anyScorerGoal()).isTrue();
        assertThat(result.anyAssistedGoal()).isFalse();
    }

    @Test
    void anAssistByAnUnrecognisedPlayerStillCounts() {
        FixtureResultSnapshot result = snapshot(1, 0, goal(30, 11L, null, "Somebody", "Normal Goal", null));

        assertThat(result.assistApiIds()).isEmpty();
        assertThat(result.anyAssistedGoal()).isTrue();
    }

    @Test
    void anExtraTimeGoalCountsButTheShootoutDoesNot() {
        assertThat(snapshot(0, 0, goal(105, 11L, null, null, "Normal Goal", null)).anyScorerGoal()).isTrue();
        assertThat(snapshot(0, 0, goal(120, 11L, 12L, null, "Penalty", "Penalty Shootout")).anyScorerGoal())
                .isFalse();
    }

    @Test
    void aGoalOnTheBoardWithoutItsEventIsNotTakenForNoScorer() {
        FixtureResultSnapshot result = snapshot(2, 0, goal(30, 11L, null, null, "Own Goal", null));

        assertThat(result.anyScorerGoal()).isTrue();
        assertThat(result.anyAssistedGoal()).isTrue();
    }
}
