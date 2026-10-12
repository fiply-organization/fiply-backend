package com.fiply.football.internal.mapper;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.ScoreDto;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class FixtureStatusGuardTest {

    private static final OffsetDateTime KICKOFF = OffsetDateTime.parse("2026-07-05T14:00:00+00:00");

    private final FixtureMapper mapper = new FixtureMapper();
    private Fixture fixture;

    @BeforeEach
    void setUp() {
        League league = League.fromApi(1001L, "Mock League", "League", null, "Mockland", null, null);
        Season season = Season.fromApi(league, 2026, null, null, true);
        fixture = Fixture.fromApi(9001L, season,
                Team.fromApi(2001L, "Home", null, null, null),
                Team.fromApi(2002L, "Away", null, null, null),
                KICKOFF, "Regular Season - 5");
    }

    private static FixtureDto dto(String shortStatus, Integer goalsHome, Integer goalsAway) {
        return new FixtureDto(
                new FixtureDto.Fixture(9001L, null, "UTC", KICKOFF, null, null, null,
                        new FixtureDto.Status(shortStatus, shortStatus, null, null)),
                new LeagueRef(1001L, "Mock League", "Mockland", null, null, 2026, "Regular Season - 5"),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Home", null, true),
                        new FixtureDto.Team(2002L, "Away", null, false)),
                new GoalsDto(goalsHome, goalsAway),
                new ScoreDto(null, new GoalsDto(goalsHome, goalsAway), null, null));
    }

    private void finishAndAnnounce() {
        mapper.update(fixture, dto("FT", 3, 1));
        fixture.announceFinished("signature", OffsetDateTime.now());
    }

    @Test
    void anAbandonedMatchWaitsInsteadOfBeingCancelled() {
        mapper.update(fixture, dto("ABD", 1, 0));

        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.ABANDONED);
    }

    @Test
    void onceWeStoppedWaitingTheProviderStillReportingAbandonedDoesNotReopenTheMatch() {
        mapper.update(fixture, dto("ABD", 1, 0));
        fixture.stopWaitingForTheRestOfTheMatch();

        mapper.update(fixture, dto("ABD", 1, 0));

        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.CANCELLED);
    }

    @Test
    void addedTimeIsKeptWhileTheMatchIsLiveAndDroppedOnceItEnds() {
        mapper.update(fixture, new FixtureDto(
                new FixtureDto.Fixture(9001L, null, "UTC", KICKOFF, null, null, null,
                        new FixtureDto.Status("First Half", "1H", 45, 2)),
                new LeagueRef(1001L, "Mock League", "Mockland", null, null, 2026, "Regular Season - 5"),
                new FixtureDto.Teams(new FixtureDto.Team(2001L, "Home", null, null),
                        new FixtureDto.Team(2002L, "Away", null, null)),
                new GoalsDto(0, 0),
                new ScoreDto(null, null, null, null)));

        assertThat(fixture.getElapsedExtra()).isEqualTo(2);

        mapper.update(fixture, dto("FT", 3, 1));

        assertThat(fixture.getElapsedExtra()).isNull();
    }

    @Test
    void aKnownStatusIsAppliedNormally() {
        mapper.update(fixture, dto("FT", 3, 1));

        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.FINISHED);
        assertThat(fixture.getGoalsHome()).isEqualTo(3);
    }

    @Test
    void anUnknownStatusCodeLeavesTheFixtureAloneInsteadOfSilentlyMarkingItUpcoming() {
        mapper.update(fixture, dto("2H", 1, 0));

        mapper.update(fixture, dto("SOMETHING_NEW", null, null));

        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.LIVE);
        assertThat(fixture.getGoalsHome())
                .as("a payload we cannot classify must not half-apply either")
                .isEqualTo(1);
    }

    @Test
    void anAnnouncedResultNeverGoesBackToUpcoming() {
        finishAndAnnounce();

        mapper.update(fixture, dto("NS", null, null));

        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.FINISHED);
    }

    @Test
    void anAnnouncedResultKeepsItsScoreWhenTheProviderSendsAnEmptyPayload() {
        finishAndAnnounce();

        mapper.update(fixture, dto("NS", null, null));

        assertThat(fixture.getGoalsHome())
                .as("wiping the score would change the signature and fake a correction event")
                .isEqualTo(3);
        assertThat(fixture.getGoalsAway()).isEqualTo(1);
    }

    @Test
    void anAnnouncedResultMayStillBeCancelled() {
        finishAndAnnounce();

        mapper.update(fixture, dto("CANC", null, null));

        assertThat(fixture.getStatus())
                .as("an annulled match is a real transition, unlike going back to not-started")
                .isEqualTo(FixtureStatus.CANCELLED);
    }

    @Test
    void anAnnouncedResultMayStillBeCorrected() {
        finishAndAnnounce();

        mapper.update(fixture, dto("FT", 3, 2));

        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.FINISHED);
        assertThat(fixture.getGoalsAway()).as("VAR corrections have to get through").isEqualTo(2);
    }

    @Test
    void aLiveFixtureCanStillGoBackAndForthBeforeAnythingIsAnnounced() {
        mapper.update(fixture, dto("1H", 0, 0));
        mapper.update(fixture, dto("PST", null, null));

        assertThat(fixture.getStatus())
                .as("the guard only protects announced results, not ordinary rescheduling")
                .isEqualTo(FixtureStatus.POSTPONED);
    }
}
