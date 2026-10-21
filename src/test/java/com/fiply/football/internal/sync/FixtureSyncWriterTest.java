package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.PlayerRef;
import com.fiply.football.internal.client.dto.common.ScoreDto;
import com.fiply.football.internal.client.dto.common.TeamRef;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.FixtureEventDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEvent;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.LeagueRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import com.fiply.football.internal.mapper.FixtureEventMapper;
import com.fiply.football.internal.mapper.FixtureMapper;
import com.fiply.shared.events.FixtureCancelledEvent;
import com.fiply.shared.events.FixtureFinishedEvent;
import com.fiply.shared.events.FixtureKickedOffEvent;
import com.fiply.shared.events.FixturePostponedEvent;
import com.fiply.shared.events.FixtureReopenedEvent;
import com.fiply.shared.events.FixtureRescheduledEvent;
import com.fiply.shared.events.FixtureResultCorrectedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureSyncWriterTest {

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureEventRepository fixtureEventRepository;

    @Mock
    LeagueRepository leagueRepository;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    TeamRepository teamRepository;

    @Mock
    ApplicationEventPublisher eventPublisher;

    FixtureSyncWriter writer;

    Fixture fixture;

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-07-05T16:00:00+00:00");

    @BeforeEach
    void setUp() {
        writer = new FixtureSyncWriter(fixtureRepository, fixtureEventRepository, leagueRepository,
                seasonRepository, teamRepository, new FixtureMapper(), new FixtureEventMapper(),
                new ResultSignatureCalculator(), eventPublisher, Clock.systemUTC());

        League league = League.fromApi(1001L, "Mock Premier League", "League", null, "Mockland", null, null);
        Season season = Season.fromApi(league, 2026, null, null, true);
        Team home = Team.fromApi(2001L, "Mock United", null, null, null);
        Team away = Team.fromApi(2002L, "Mock City", null, null, null);
        fixture = Fixture.fromApi(9001L, season, home, away,
                OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), "Regular Season - 5");
    }

    private FixtureDto finishedDto(int goalsHome, int goalsAway) {
        return new FixtureDto(
                new FixtureDto.Fixture(9001L,
                        OffsetDateTime.parse("2026-07-05T14:00:00+00:00"),
                        new FixtureDto.Status("FT", 90, null)),
                new LeagueRef(1001L, "Mock Premier League", "Mockland", null, null, 2026, "Regular Season - 5"),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Mock United", null, true),
                        new FixtureDto.Team(2002L, "Mock City", null, false)),
                new GoalsDto(goalsHome, goalsAway),
                new ScoreDto(new GoalsDto(goalsHome, goalsAway), null)
        );
    }

    private FixtureDto cancelledDto() {
        return new FixtureDto(
                new FixtureDto.Fixture(9001L,
                        OffsetDateTime.parse("2026-07-05T14:00:00+00:00"),
                        new FixtureDto.Status("CANC", null, null)),
                new LeagueRef(1001L, "Mock Premier League", "Mockland", null, null, 2026, null),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Mock United", null, null),
                        new FixtureDto.Team(2002L, "Mock City", null, null)),
                new GoalsDto(null, null),
                null
        );
    }

    private FixtureDto scheduledDto(OffsetDateTime kickoff) {
        return new FixtureDto(
                new FixtureDto.Fixture(9001L, kickoff,
                        new FixtureDto.Status("NS", null, null)),
                new LeagueRef(1001L, "Mock Premier League", "Mockland", null, null, 2026, "Regular Season - 5"),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Mock United", null, true),
                        new FixtureDto.Team(2002L, "Mock City", null, false)),
                new GoalsDto(null, null),
                null
        );
    }

    private FixtureEventDto goalEvent(long playerApiId, Long assistApiId) {
        return new FixtureEventDto(
                new FixtureEventDto.Time(12, null),
                new TeamRef(2001L, "Mock United", null),
                new PlayerRef(playerApiId, "Scorer", null),
                new PlayerRef(assistApiId, assistApiId != null ? "Assist" : null, null),
                "Goal", "Normal Goal", null);
    }

    @Test
    void applyFinished_firstTime_announcesAndPublishesFinishedEvent() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.applyFinished(finishedDto(2, 1), List.of(goalEvent(4003L, 4002L)), NOW);

        assertThat(fixture.finishAnnounced()).isTrue();
        assertThat(fixture.getResultSignature()).isNotBlank();
        verify(fixtureEventRepository).deleteByFixture(fixture);
        verify(fixtureEventRepository).saveAll(any());
        verify(eventPublisher).publishEvent(any(FixtureFinishedEvent.class));
        verify(eventPublisher, never()).publishEvent(any(FixtureResultCorrectedEvent.class));
    }

    @Test
    void applyFinished_rerunWithSameData_publishesNothingMore() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        List<FixtureEventDto> events = List.of(goalEvent(4003L, 4002L));

        writer.applyFinished(finishedDto(2, 1), events, NOW);
        writer.applyFinished(finishedDto(2, 1), events, NOW.plusMinutes(5));

        verify(eventPublisher, times(1)).publishEvent(any(FixtureFinishedEvent.class));
        verify(eventPublisher, never()).publishEvent(any(FixtureResultCorrectedEvent.class));
    }

    @Test
    void applyFinished_afterAnnouncementWithChangedResult_publishesCorrectedEvent() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.applyFinished(finishedDto(2, 1), List.of(goalEvent(4003L, 4002L)), NOW);
        writer.applyFinished(finishedDto(2, 1), List.of(goalEvent(4005L, null)), NOW.plusMinutes(10));

        verify(eventPublisher, times(1)).publishEvent(any(FixtureFinishedEvent.class));
        verify(eventPublisher, times(1)).publishEvent(any(FixtureResultCorrectedEvent.class));
    }

    @Test
    void upsertFixture_movedKickoff_publishesRescheduledEvent() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        OffsetDateTime moved = OffsetDateTime.parse("2026-07-12T14:00:00+00:00");

        writer.upsertFixture(scheduledDto(moved));

        assertThat(fixture.getKickoffAt()).isEqualTo(moved);
        verify(eventPublisher).publishEvent(any(FixtureRescheduledEvent.class));
    }

    @Test
    void upsertFixture_sameKickoff_saysNothingAboutTheSchedule() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.upsertFixture(scheduledDto(fixture.getKickoffAt()));

        verify(eventPublisher, never()).publishEvent(any(FixtureRescheduledEvent.class));
    }

    @Test
    void voidAbandoned_givesUpOnceAndVoidsTheBets() {
        FixtureMapper mapper = new FixtureMapper();
        mapper.update(fixture, new FixtureDto(
                new FixtureDto.Fixture(9001L, fixture.getKickoffAt(),
                        new FixtureDto.Status("ABD", 60, null)),
                new LeagueRef(1001L, "Mock Premier League", "Mockland", null, null, 2026, "Regular Season - 5"),
                null, new GoalsDto(1, 0), null));
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.voidAbandoned(9001L);
        writer.voidAbandoned(9001L);

        assertThat(fixture.getStatus()).isEqualTo(FixtureStatus.CANCELLED);
        verify(eventPublisher, times(1)).publishEvent(any(FixtureCancelledEvent.class));
    }

    @Test
    void voidAbandoned_leavesAMatchThatWasFinishedAfterAll() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        writer.applyFinished(finishedDto(1, 0), List.of(), NOW);

        writer.voidAbandoned(9001L);

        verify(eventPublisher, never()).publishEvent(any(FixtureCancelledEvent.class));
    }

    private FixtureDto postponedDto(OffsetDateTime kickoff) {
        return new FixtureDto(
                new FixtureDto.Fixture(9001L, kickoff,
                        new FixtureDto.Status("PST", null, null)),
                new LeagueRef(1001L, "Mock Premier League", "Mockland", null, null, 2026, "Regular Season - 5"),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Mock United", null, null),
                        new FixtureDto.Team(2002L, "Mock City", null, null)),
                new GoalsDto(null, null),
                null
        );
    }

    @Test
    void aPostponementIsAnnouncedOnceAndOnlyOnTheWayIn() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.upsertFixture(postponedDto(fixture.getKickoffAt()));
        writer.upsertFixture(postponedDto(fixture.getKickoffAt()));
        writer.upsertSchedule(postponedDto(fixture.getKickoffAt()));

        verify(eventPublisher, times(1)).publishEvent(any(FixturePostponedEvent.class));
        verify(eventPublisher, never()).publishEvent(any(FixtureReopenedEvent.class));
    }

    @Test
    void aPostponedMatchWithANewDateReopensForBetting() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        OffsetDateTime newDate = OffsetDateTime.parse("2026-08-19T18:45:00+00:00");
        writer.upsertFixture(postponedDto(fixture.getKickoffAt()));

        writer.upsertSchedule(scheduledDto(newDate));

        verify(eventPublisher).publishEvent(any(FixtureReopenedEvent.class));
        verify(eventPublisher).publishEvent(any(FixtureRescheduledEvent.class));
    }

    @Test
    void aPostponedMatchThatIsCalledOffIsNotReopened() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        writer.upsertFixture(postponedDto(fixture.getKickoffAt()));

        writer.applyCancelled(cancelledDto());

        verify(eventPublisher, never()).publishEvent(any(FixtureReopenedEvent.class));
        verify(eventPublisher).publishEvent(any(FixtureCancelledEvent.class));
    }

    private FixtureDto liveDto(int goalsHome, int goalsAway) {
        return new FixtureDto(
                new FixtureDto.Fixture(9001L, fixture.getKickoffAt(),
                        new FixtureDto.Status("1H", 3, null)),
                new LeagueRef(1001L, "Mock Premier League", "Mockland", null, null, 2026, "Regular Season - 5"),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Mock United", null, null),
                        new FixtureDto.Team(2002L, "Mock City", null, null)),
                new GoalsDto(goalsHome, goalsAway),
                null
        );
    }

    private FixtureDto liveDtoWithEvents(List<FixtureEventDto> events) {
        FixtureDto live = liveDto(1, 0);
        return new FixtureDto(live.fixture(), live.league(), live.teams(), live.goals(), live.score(), events);
    }

    @Test
    void aLiveMatchKeepsItsTimelineAsTheEventsComeIn() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        when(fixtureEventRepository.findByFixture(fixture)).thenReturn(List.of());

        writer.upsertFixture(liveDtoWithEvents(List.of(goalEvent(7001L, 7002L))));

        verify(fixtureEventRepository).deleteByFixture(fixture);
        verify(fixtureEventRepository).saveAll(ArgumentMatchers.<List<FixtureEvent>>argThat(events ->
                events.size() == 1 && events.getFirst().getPlayerApiId() == 7001L));
    }

    @Test
    void anUnchangedLiveTimelineIsNotRewritten() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        FixtureEvent stored = new FixtureEventMapper().toEntity(goalEvent(7001L, 7002L), fixture).orElseThrow();
        when(fixtureEventRepository.findByFixture(fixture)).thenReturn(List.of(stored));

        writer.upsertFixture(liveDtoWithEvents(List.of(goalEvent(7001L, 7002L))));

        verify(fixtureEventRepository, never()).deleteByFixture(any());
        verify(fixtureEventRepository, never()).saveAll(any());
    }

    @Test
    void aListingWithoutEventsLeavesTheTimelineAlone() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.upsertFixture(liveDto(1, 0));

        verify(fixtureEventRepository, never()).findByFixture(any());
        verify(fixtureEventRepository, never()).deleteByFixture(any());
    }

    @Test
    void theKickOffIsAnnouncedOnceWhenTheMatchGoesLive() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.upsertFixture(liveDto(0, 0));
        writer.upsertFixture(liveDto(1, 0));

        verify(eventPublisher, times(1)).publishEvent(any(FixtureKickedOffEvent.class));
    }

    @Test
    void applyCancelled_publishesEventOnlyOnTransition() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        writer.applyCancelled(cancelledDto());
        writer.applyCancelled(cancelledDto());

        verify(eventPublisher, times(1)).publishEvent(any(FixtureCancelledEvent.class));
    }

    @Test
    void aPastMatchIsRecordedAsAlreadyAnnouncedWithoutTellingAnyone() {
        League league = League.fromApi(1001L, "Mock Premier League", "League", null, "Mockland", null, null);
        Season season = Season.fromApi(league, 2026, null, null, false);
        Team home = Team.fromApi(2001L, "Mock United", null, null, null);
        Team relegated = Team.fromApi(2002L, "Mock City", null, null, null);
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.empty());
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        when(teamRepository.findByApiId(2002L)).thenReturn(Optional.empty(), Optional.of(relegated));
        when(leagueRepository.findByApiId(1001L)).thenReturn(Optional.of(league));
        when(seasonRepository.findByLeagueAndYear(league, 2026)).thenReturn(Optional.of(season));
        when(fixtureRepository.save(any(Fixture.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(writer.recordPastFixture(finishedDto(2, 1))).isTrue();

        verify(teamRepository).save(ArgumentMatchers.argThat(team -> team.getApiId() == 2002L
                && "Mock City".equals(team.getName())));
        verify(fixtureRepository).save(ArgumentMatchers.argThat(saved -> saved.getStatus() == FixtureStatus.FINISHED
                && saved.finishAnnounced()
                && saved.getFinishedAnnouncedAt().isEqual(saved.getKickoffAt())));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void aPastMatchAlreadyStoredOrNotFinishedIsLeftAlone() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));

        assertThat(writer.recordPastFixture(finishedDto(2, 1))).isFalse();
        assertThat(writer.recordPastFixture(cancelledDto())).isFalse();

        verify(fixtureRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void missingEventsAreFilledButStoredOnesAreNotReplaced() {
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture));
        when(fixtureEventRepository.findByFixture(fixture)).thenReturn(List.of(), List.of(mock(FixtureEvent.class)));
        List<FixtureEventDto> events = List.of(goalEvent(501L, null));

        writer.fillMissingEvents(9001L, events);
        writer.fillMissingEvents(9001L, events);

        verify(fixtureEventRepository, times(1)).saveAll(ArgumentMatchers.<List<FixtureEvent>>argThat(saved -> saved.size() == 1));
    }
}
