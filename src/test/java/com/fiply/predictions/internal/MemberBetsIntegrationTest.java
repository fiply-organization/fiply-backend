package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/member-bets-seed.sql")
class MemberBetsIntegrationTest {

    private static final UUID VIEWER = UUID.fromString("9d000000-0000-0000-0000-000000000001");
    private static final UUID MATE = UUID.fromString("9d000000-0000-0000-0000-000000000002");
    private static final UUID OUTSIDER = UUID.fromString("9d000000-0000-0000-0000-000000000003");
    private static final UUID GROUP = UUID.fromString("9da00000-0000-0000-0000-000000000001");
    private static final UUID OUTSIDER_GROUP = UUID.fromString("9da00000-0000-0000-0000-000000000002");
    private static final long LEAGUE = 983001L;
    private static final long CLOSED_PICKS = 983011L;
    private static final long OPEN_PICKS = 983012L;
    private static final long OTHER_GROUP_LEAGUE = 983013L;
    private static final long FINISHED_PICKS = 983014L;
    private static final LocalDate DAY = LocalDate.of(2025, 2, 14);
    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");

    @Autowired
    PredictionQueryService predictionQueryService;

    @Autowired
    SeasonMarketService seasonMarketService;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private void signedInAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void aDayListsTheGroupsKickedOffMatchesTheyBetOn() {
        signedInAs(VIEWER);

        List<CompetitionFixture> day = predictionQueryService.comparedDay(MATE, DAY, GROUP, null, WARSAW);

        assertThat(day).extracting(CompetitionFixture::fixtureId)
                .as("by kickoff; not the match nobody bet on, not the postponed one, not another group's league")
                .containsExactly(983101L, 983102L);
        CompetitionFixture settled = day.getFirst();
        assertThat(settled.bets()).extracting(PredictionResultView.BetResult::predicted).containsExactly("2:1");
        assertThat(settled.viewerBets()).extracting(PredictionResultView.BetResult::predicted)
                .containsExactly("1:1");
        assertThat(settled.prediction().points()).isEqualTo(4);
    }

    @Test
    void aMatchUnderWayShowsTheirBetsAsPendingWithNoPointsYet() {
        signedInAs(VIEWER);

        CompetitionFixture live = predictionQueryService.comparedDay(MATE, DAY, GROUP, null, WARSAW).getLast();

        assertThat(live.status()).isEqualTo("live");
        assertThat(live.bets()).singleElement().satisfies(bet -> {
            assertThat(bet.predicted()).isEqualTo("1:0");
            assertThat(bet.result()).isEqualTo(PredictionResult.PENDING);
            assertThat(bet.outcome()).isNull();
            assertThat(bet.points()).isNull();
        });
    }

    @Test
    void aMatchOnlyIBetOnIsNotTheirsToShow() {
        signedInAs(VIEWER);

        assertThat(predictionQueryService.comparedDay(MATE, LocalDate.of(2025, 2, 22), GROUP, null, WARSAW))
                .isEmpty();
        assertThat(predictionQueryService.comparedDay(MATE, DAY, GROUP, null, WARSAW))
                .allSatisfy(card -> assertThat(card.bets()).isNotEmpty());
    }

    @Test
    void aCompetitionTheGroupDoesNotTrackGivesAnEmptyDay() {
        signedInAs(VIEWER);

        assertThat(predictionQueryService.comparedDay(MATE, DAY, GROUP, 983002L, WARSAW)).isEmpty();
        assertThat(predictionQueryService.comparedDay(MATE, DAY, GROUP, LEAGUE, WARSAW)).hasSize(2);
    }

    @Test
    void theDayStripMarksOnlyDaysWithSomethingToCompare() {
        signedInAs(VIEWER);

        FixtureDays days = predictionQueryService.comparedDays(MATE, YearMonth.of(2025, 2), GROUP, null, WARSAW);

        assertThat(days.days()).as("not the 22nd, where only I bet")
                .containsExactly(DAY, LocalDate.of(2025, 2, 20));
        assertThat(days.markers()).allSatisfy(marker -> {
            assertThat(marker.inMyGroups()).isTrue();
            assertThat(marker.elsewhere()).isFalse();
        });
    }

    @Test
    void myOwnIdOpensMyOwnSheetWithTheSameRules() {
        signedInAs(VIEWER);

        List<CompetitionFixture> day = predictionQueryService.comparedDay(VIEWER, DAY, GROUP, null, WARSAW);

        assertThat(day).extracting(CompetitionFixture::fixtureId).containsExactly(983101L, 983102L);
        assertThat(day).allSatisfy(card -> assertThat(card.bets()).isEqualTo(card.viewerBets()));
        assertThat(predictionQueryService.comparedDays(VIEWER, YearMonth.of(2025, 2), GROUP, null, WARSAW).days())
                .contains(DAY);
        assertThat(seasonMarketService.memberCompetitions(VIEWER, GROUP, null))
                .extracting(SeasonMarketRow::leagueApiId)
                .containsExactlyInAnyOrder(CLOSED_PICKS, OPEN_PICKS);
    }

    @Test
    void somebodyOutsideTheGroupCannotBeComparedEvenIfWeShareAnother() {
        signedInAs(VIEWER);

        assertThatThrownBy(() -> predictionQueryService.comparedDay(OUTSIDER, DAY, GROUP, null, WARSAW))
                .isInstanceOf(UserNotVisibleException.class);
        assertThatThrownBy(() -> predictionQueryService.comparedDays(OUTSIDER, YearMonth.of(2025, 2), GROUP, null,
                WARSAW))
                .isInstanceOf(UserNotVisibleException.class);
        assertThatThrownBy(() -> predictionQueryService.comparedDay(MATE, DAY, UUID.randomUUID(), null, WARSAW))
                .isInstanceOf(UnknownGroupException.class);
    }

    @Test
    void theSeasonComparisonShowsMatchesFromKickoffNotOnlyOnceFinished() {
        signedInAs(VIEWER);

        PredictionHistory sheet = predictionQueryService.comparedFixtures(MATE, LEAGUE, 2024, null, null);

        assertThat(sheet.rows()).extracting(CompetitionFixture::fixtureId)
                .as("the live match is in, the postponed one is not")
                .containsExactly(983107L, 983106L, 983102L, 983103L, 983101L);
        assertThat(sheet.total()).isEqualTo(5);
    }

    @Test
    void theirSeasonTabListsOnlyTheGroupsCompetitionsWithTheirCounts() {
        signedInAs(VIEWER);

        List<SeasonMarketRow> rows = seasonMarketService.memberCompetitions(MATE, GROUP, null);

        assertThat(rows).extracting(SeasonMarketRow::leagueApiId)
                .containsExactlyInAnyOrder(CLOSED_PICKS, OPEN_PICKS);
        assertThat(rows).allSatisfy(row -> assertThat(row.betsPlaced()).isEqualTo(1));
    }

    @Test
    void theirPickShowsOnlyOnceTheMarketHasClosedAndNobodysPopularityIsShown() {
        signedInAs(VIEWER);

        SeasonMarketView closed = winnerMarket(seasonMarketService.memberMarkets(CLOSED_PICKS, MATE, GROUP, null));
        SeasonMarketView.Summary open = seasonMarketService.memberMarkets(OPEN_PICKS, MATE, GROUP, null);

        assertThat(closed.status()).isEqualTo(SeasonMarketView.Status.CLOSED);
        assertThat(closed.myPick().id()).as("their pick, not mine").isEqualTo(983001L);
        assertThat(closed.myPick().name()).isEqualTo("Member Home FC");
        assertThat(closed.distribution()).isNull();
        assertThat(winnerMarket(open).status()).isEqualTo(SeasonMarketView.Status.OPEN);
        assertThat(winnerMarket(open).myPick()).as("an open pick could still be copied").isNull();
        assertThat(open.betsPlaced()).as("the count does not give the pick away").isEqualTo(1);
    }

    @Test
    void anotherGroupsCompetitionOrAStrangersPicksAreNotFound() {
        signedInAs(VIEWER);

        assertThatThrownBy(() -> seasonMarketService.memberMarkets(OTHER_GROUP_LEAGUE, MATE, GROUP, null))
                .isInstanceOf(CompetitionNotFoundException.class);
        assertThatThrownBy(() -> seasonMarketService.memberMarkets(CLOSED_PICKS, OUTSIDER, GROUP, null))
                .isInstanceOf(UserNotVisibleException.class);
        assertThatThrownBy(() -> seasonMarketService.memberCompetitions(OUTSIDER, GROUP, null))
                .isInstanceOf(UserNotVisibleException.class);
        assertThat(seasonMarketService.memberCompetitions(OUTSIDER, OUTSIDER_GROUP, null))
                .extracting(SeasonMarketRow::leagueApiId)
                .containsExactly(OTHER_GROUP_LEAGUE);
    }

    @Test
    void aFinishedSeasonTheGroupTrackedShowsTheirSettledPicks() {
        signedInAs(VIEWER);

        assertThat(seasonMarketService.memberCompetitions(MATE, GROUP, 2025)).singleElement().satisfies(row -> {
            assertThat(row.leagueApiId()).isEqualTo(FINISHED_PICKS);
            assertThat(row.hits()).isEqualTo(1);
            assertThat(row.points()).isEqualTo(10);
        });
        SeasonMarketView.Summary finished = seasonMarketService.memberMarkets(FINISHED_PICKS, MATE, GROUP, 2025);
        SeasonMarketView winner = winnerMarket(finished);

        assertThat(finished.seasonYear()).isEqualTo(2025);
        assertThat(winner.status()).isEqualTo(SeasonMarketView.Status.RESOLVED);
        assertThat(winner.myPick().id()).isEqualTo(983001L);
        assertThat(winner.myPick().previousSeasonLabel()).isNull();
        assertThat(winner.results()).extracting(SeasonMarketView.Pick::id).containsExactly(983001L);
        assertThat(winner.points()).isEqualTo(10);
    }

    @Test
    void aSeasonTheGroupNeverTrackedIsNotFound() {
        signedInAs(VIEWER);

        assertThatThrownBy(() -> seasonMarketService.memberMarkets(FINISHED_PICKS, MATE, GROUP, null))
                .as("no current season")
                .isInstanceOf(CompetitionNotFoundException.class);
        assertThatThrownBy(() -> seasonMarketService.memberMarkets(CLOSED_PICKS, MATE, GROUP, 2025))
                .isInstanceOf(CompetitionNotFoundException.class);
        assertThatThrownBy(() -> seasonMarketService.memberMarkets(OTHER_GROUP_LEAGUE, MATE, GROUP, 2026))
                .isInstanceOf(CompetitionNotFoundException.class);
        assertThat(seasonMarketService.memberCompetitions(MATE, GROUP, 2019)).isEmpty();
    }

    private static SeasonMarketView winnerMarket(SeasonMarketView.Summary summary) {
        return summary.markets().stream()
                .filter(market -> market.type() == SeasonMarketType.COMPETITION_WINNER)
                .findFirst()
                .orElseThrow();
    }
}
