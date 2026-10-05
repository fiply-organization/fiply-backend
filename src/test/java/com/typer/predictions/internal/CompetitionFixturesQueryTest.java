package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.shared.game.CardsBucket;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.FixturePort.FixtureListItem;
import com.typer.predictions.internal.port.FixturePort.FixtureState;
import com.typer.predictions.internal.port.FixturePort.TeamRef;
import com.typer.predictions.internal.port.GroupContextPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompetitionFixturesQueryTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private static final long LEAGUE = 1001L;
    private static final UUID USER = UUID.randomUUID();
    private static final LocalDate DATE = LocalDate.parse("2026-07-06");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-07-06T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    CompetitionPort competitionPort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    CurrentUserPort currentUserPort;

    private PredictionQueryService service() {
        return new PredictionQueryService(repository, fixturePort, competitionPort, groupContextPort, currentUserPort, new PredictionLock(CLOCK), CLOCK);
    }

    private void stubWorld() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(LEAGUE, DATE, ZONE)).thenReturn(List.of(
                item(100, FixtureState.UPCOMING, NOW.plusHours(2), null, null),
                item(150, FixtureState.UPCOMING, NOW.plusHours(2), null, null),
                item(200, FixtureState.UPCOMING, NOW.plusHours(2), null, null),
                item(300, FixtureState.LIVE, NOW.minusMinutes(30), 1, 0),
                item(400, FixtureState.FINISHED, NOW.minusHours(3), 2, 2)
        ));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of(
                UserPrediction.exactScore(USER, 200, 2, 1),
                UserPrediction.scorer(USER, 200, 4003),
                UserPrediction.assist(USER, 200, 4004),
                UserPrediction.cards(USER, 200, CardsBucket.ONE_TO_FOUR),
                UserPrediction.exactScore(USER, 150, 1, 0),
                UserPrediction.exactScore(USER, 400, 1, 1),
                UserPrediction.scorer(USER, 400, 4003)
        ));
    }

    @Test
    void aTieDecidedFromTheSpotCarriesBothTheScoreAndTheShootOut() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(LEAGUE, DATE, ZONE)).thenReturn(List.of(
                new FixtureListItem(500, LEAGUE, NOW.minusHours(3), DATE, FixtureState.FINISHED, null,
                        new TeamRef(5000, "Home", "HOM", "h"),
                        new TeamRef(5001, "Away", "AWY", "a"),
                        1, 1, "Final", 4, 5, null, null)));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of());

        List<CompetitionFixture> cards = service().competitionFixtures(LEAGUE, DATE, FixtureFilter.ALL, null, ZONE);

        assertThat(cards).singleElement().satisfies(card -> {
            assertThat(card.round())
                    .as("the tab set for a competition depends on its rounds, and the client should not "
                            + "keep a hardcoded map of which competition has a knockout stage")
                    .isEqualTo("Final");
            assertThat(card.score())
                    .as("bets settle on the score at the end of play, so that pair stays untouched and "
                            + "the shoot-out arrives beside it")
                    .isEqualTo(new CompetitionFixture.Score(1, 1, 4, 5));
        });
    }

    @Test
    void all_returnsEveryFixtureWithSummaries() {
        stubWorld();

        List<CompetitionFixture> cards = service().competitionFixtures(LEAGUE, DATE, FixtureFilter.ALL, null, ZONE);

        assertThat(ids(cards)).containsExactly(100L, 150L, 200L, 300L, 400L);
        assertThat(byId(cards, 100).prediction().betsPlaced())
                .as("nothing placed still says how many markets the match offers")
                .isZero();
        assertThat(byId(cards, 100).prediction().betsTotal()).isEqualTo(4);
        assertThat(byId(cards, 100).status()).isEqualTo("scheduled");
        assertThat(byId(cards, 100).lockTime()).isEqualTo(byId(cards, 100).kickoffTime());
        assertThat(byId(cards, 200).prediction().betsPlaced()).isEqualTo(4);
        assertThat(byId(cards, 200).prediction().betsTotal()).isEqualTo(4);
        assertThat(byId(cards, 200).prediction().exactScoreLabel()).isEqualTo("2:1");
        assertThat(byId(cards, 300).status()).isEqualTo("live");
        assertThat(byId(cards, 300).liveMinute()).isEqualTo(30);
        assertThat(byId(cards, 300).score()).isEqualTo(new CompetitionFixture.Score(1, 0, null, null));
        assertThat(byId(cards, 400).prediction().betsPlaced()).isEqualTo(2);
    }

    @Test
    void toPredict_upcomingWithAMarketStillOpenToPick() {
        stubWorld();
        assertThat(ids(service().competitionFixtures(LEAGUE, DATE, FixtureFilter.TO_PREDICT, null, ZONE)))
                .as("a card with one of four markets picked still has something to predict")
                .containsExactly(100L, 150L);
    }

    @Test
    void placed_everyMarketPickedInAnyPhase() {
        stubWorld();
        assertThat(ids(service().competitionFixtures(LEAGUE, DATE, FixtureFilter.PLACED, null, ZONE)))
                .containsExactly(200L);
    }

    @Test
    void live_onlyLiveFixtures() {
        stubWorld();
        assertThat(ids(service().competitionFixtures(LEAGUE, DATE, FixtureFilter.LIVE, null, ZONE)))
                .containsExactly(300L);
    }

    @Test
    void resolved_onlyFinishedOnesIBetOn() {
        stubWorld();
        assertThat(ids(service().competitionFixtures(LEAGUE, DATE, FixtureFilter.RESOLVED, null, ZONE)))
                .containsExactly(400L);
    }

    @Test
    void resolved_leavesOutAFinishedFixtureWithoutMyBet() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(LEAGUE, DATE, ZONE)).thenReturn(List.of(
                item(400, FixtureState.FINISHED, NOW.minusHours(3), 2, 2),
                item(500, FixtureState.FINISHED, NOW.minusHours(4), 1, 0)
        ));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of(
                UserPrediction.exactScore(USER, 400, 1, 1)
        ));

        assertThat(ids(service().competitionFixtures(LEAGUE, DATE, FixtureFilter.RESOLVED, null, ZONE)))
                .as("symmetry with PLACED: the tab shows my bets, not everybody's finished matches")
                .containsExactly(400L);
    }

    @Test
    void nullFilter_defaultsToAll() {
        stubWorld();
        assertThat(ids(service().competitionFixtures(LEAGUE, DATE, null, null, ZONE))).hasSize(5);
    }

    @Test
    void groupId_notTrackingLeague_returnsEmpty() {
        UUID groupId = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(groupContextPort.leaguesTrackedByGroup(USER, groupId)).thenReturn(Optional.of(Set.of(LEAGUE + 1)));

        assertThat(service().competitionFixtures(LEAGUE, DATE, FixtureFilter.ALL, groupId, ZONE)).isEmpty();
    }

    @Test
    void groupId_ofAGroupIAmNotIn_isRefusedRatherThanReturningEmpty() {
        UUID stranger = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(groupContextPort.leaguesTrackedByGroup(USER, stranger)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().competitionFixtures(LEAGUE, DATE, FixtureFilter.ALL, stranger, ZONE))
                .isInstanceOf(UnknownGroupException.class);
    }

    @Test
    void groupId_trackingLeague_returnsFixtures() {
        UUID groupId = UUID.randomUUID();
        when(groupContextPort.leaguesTrackedByGroup(USER, groupId)).thenReturn(Optional.of(Set.of(LEAGUE)));
        stubWorld();

        assertThat(ids(service().competitionFixtures(LEAGUE, DATE, FixtureFilter.ALL, groupId, ZONE))).hasSize(5);
    }

    private static FixtureListItem item(long id, FixtureState state, OffsetDateTime kickoff, Integer goalsHome, Integer goalsAway) {
        Integer liveMinute = state == FixtureState.LIVE ? 30 : null;
        return new FixtureListItem(id, LEAGUE, kickoff, kickoff.toLocalDate(), state, liveMinute,
                new TeamRef(id * 10, "Home" + id, "H" + id, "h" + id),
                new TeamRef(id * 10 + 1, "Away" + id, "A" + id, "a" + id),
                goalsHome, goalsAway, "Regular Season - 12", null, null, null, null);
    }

    private static List<Long> ids(List<CompetitionFixture> cards) {
        return cards.stream().map(CompetitionFixture::fixtureId).toList();
    }

    private static CompetitionFixture byId(List<CompetitionFixture> cards, long id) {
        return cards.stream().filter(card -> card.fixtureId() == id).findFirst().orElseThrow();
    }
}
