package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/season-markets-seed.sql")
class SeasonMarketIntegrationTest {

    private static final long LEAGUE = 910001L;
    private static final long CUP = 910002L;
    private static final long CHAMPION = 910001L;
    private static final long RUNNER_UP = 910002L;
    private static final long SCORER = 910001L;
    private static final UUID PICKER = UUID.fromString("91e00000-0000-0000-0000-000000000001");

    @Autowired
    SeasonMarketService marketService;

    @Autowired
    SeasonPredictionCommandService commandService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    SeasonMarketUnlock unlock;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from user_predictions where league_api_id = ?", LEAGUE);
        jdbcTemplate.update("delete from season_market_results where league_api_id = ?", LEAGUE);
        jdbcTemplate.update("delete from season_market_voids where league_api_id = ?", LEAGUE);
        jdbcTemplate.update("update standings set group_label = 'Season League' where season_id = 910001");
        jdbcTemplate.update("update seasons set start_date = (now() + interval '10 days')::date where id = 910001");
        jdbcTemplate.update("delete from player_statistics where season_id = 910091");
        jdbcTemplate.update("delete from seasons where id = 910091");
        unlock.set(false, null);
    }

    private void signedIn() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(PICKER.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private static SaveSeasonPicksCommand.Pick team(SeasonMarketType type, long teamApiId) {
        return new SaveSeasonPicksCommand.Pick(type, teamApiId, null);
    }

    private static SaveSeasonPicksCommand.Pick player(SeasonMarketType type, long playerApiId) {
        return new SaveSeasonPicksCommand.Pick(type, null, playerApiId);
    }

    @Test
    void aLeagueWithATableOffersSixMarketsAndTheDeadlineIsTheSeasonStart() {
        signedIn();

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);

        assertThat(summary.betsTotal())
                .as("the provider labels a plain league's single table with the league name, so a table is "
                        + "one table when it carries one distinct label, not when it carries none")
                .isEqualTo(6);
        assertThat(summary.markets()).extracting(SeasonMarketView::type)
                .as("a league is won on points and has no final, so nobody comes second in one")
                .doesNotContain(SeasonMarketType.RUNNER_UP);
        assertThat(summary.betsPlaced()).isZero();
        assertThat(summary.seasonYear()).isEqualTo(2026);
        assertThat(summary.deadline()).isNotNull();
        assertThat(summary.markets())
                .extracting(SeasonMarketView::status)
                .containsOnly(SeasonMarketView.Status.OPEN);
    }

    @Test
    void aGroupStageOffersOnlyThePlayerMarkets() {
        signedIn();
        jdbcTemplate.update("update standings set group_label = 'Group A' where season_id = 910001 and team_id = 910001");
        jdbcTemplate.update("update standings set group_label = 'Group B' where season_id = 910001 and team_id = 910002");

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);

        assertThat(summary.betsTotal())
                .as("rank restarts in every group, so a winner and a bottom side mean nothing here")
                .isEqualTo(4);
        assertThat(summary.markets()).extracting(SeasonMarketView::type)
                .doesNotContain(SeasonMarketType.COMPETITION_WINNER, SeasonMarketType.RUNNER_UP,
                        SeasonMarketType.WORST_RELEGATED);
    }

    @Test
    void picksCloseWhenTheSeasonStartsNotWhenOurOldestSyncedMatchWas() {
        signedIn();

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);

        assertThat(summary.deadline().toLocalTime())
                .as("the only fixture we hold is not on the season's start date, so it is not the first "
                        + "whistle and the date stands in for it")
                .isEqualTo(java.time.LocalTime.MIDNIGHT);
        assertThat(summary.deadline())
                .as("the seeded season starts in ten days while its only fixture kicks off in seven, so a "
                        + "deadline taken from fixtures would be earlier. The sync window holds a rolling few "
                        + "days, which would put that deadline permanently in the past and close every market")
                .isAfter(java.time.OffsetDateTime.now().plusDays(8));
    }

    @Test
    void theUnlockReopensTheMarketsOfAStartedSeasonUntilItIsTurnedOff() {
        signedIn();
        jdbcTemplate.update("update seasons set start_date = (now() - interval '3 days')::date where id = 910001");
        assertThat(marketService.markets(LEAGUE).markets()).extracting(SeasonMarketView::status)
                .containsOnly(SeasonMarketView.Status.CLOSED);

        unlock.set(true, null);
        SeasonMarketView.Summary reopened = marketService.markets(LEAGUE);
        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION))));

        assertThat(reopened.markets()).extracting(SeasonMarketView::status)
                .containsOnly(SeasonMarketView.Status.OPEN);
        assertThat(reopened.markets()).extracting(SeasonMarketView::deadline)
                .as("the deadline that closed them is behind us, so a reopened market has none")
                .containsOnlyNulls();
        assertThat(reopened.deadline()).isNull();

        unlock.set(false, null);
        SeasonMarketView.Summary closedAgain = marketService.markets(LEAGUE);
        assertThat(closedAgain.markets()).extracting(SeasonMarketView::status)
                .containsOnly(SeasonMarketView.Status.CLOSED);
        assertThat(closedAgain.betsPlaced())
                .as("closing again keeps the pick placed while the markets were open")
                .isEqualTo(1);
    }
    @Test
    void reopenedMarketsCountDownToTheUnlocksClosingDateAndCloseOnTheirOwnPastIt() {
        signedIn();
        jdbcTemplate.update("update seasons set start_date = (now() - interval '3 days')::date where id = 910001");
        OffsetDateTime closesAt = OffsetDateTime.now().plusDays(5).truncatedTo(ChronoUnit.SECONDS);

        unlock.set(true, closesAt);
        SeasonMarketView.Summary reopened = marketService.markets(LEAGUE);
        SeasonMarketRow row = marketService.myCompetitions().stream()
                .filter(candidate -> candidate.leagueApiId() == LEAGUE)
                .findFirst()
                .orElseThrow();

        assertThat(reopened.markets()).extracting(SeasonMarketView::status)
                .containsOnly(SeasonMarketView.Status.OPEN);
        assertThat(reopened.markets()).extracting(SeasonMarketView::deadline)
                .as("a reopened market closes when the unlock does, so that is the date players count down to")
                .allSatisfy(deadline -> assertThat(deadline).isEqualTo(closesAt));
        assertThat(reopened.deadline()).isEqualTo(closesAt);
        assertThat(row.deadline()).isEqualTo(closesAt);
        assertThat(row.deadlineUnknown()).isFalse();

        unlock.set(true, OffsetDateTime.now().minusMinutes(1));

        assertThat(marketService.markets(LEAGUE).markets()).extracting(SeasonMarketView::status)
                .as("past its closing date the unlock is over without anyone turning it off")
                .containsOnly(SeasonMarketView.Status.CLOSED);
        assertThatThrownBy(() -> commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION)))))
                .isInstanceOf(SeasonMarketClosedException.class);
    }

    @Test
    void picksSurviveTheSchemaAndComeBackWithResolvedNames() {
        signedIn();

        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION),
                player(SeasonMarketType.TOP_SCORER, SCORER))));

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);
        assertThat(summary.betsPlaced()).isEqualTo(2);
        assertThat(marketOf(summary, SeasonMarketType.COMPETITION_WINNER).myPick().name()).isEqualTo("Champion FC");
        assertThat(marketOf(summary, SeasonMarketType.TOP_SCORER).myPick().name()).isEqualTo("Top Scorer");
        assertThat(marketOf(summary, SeasonMarketType.TOP_ASSISTS).myPick()).isNull();
    }

    @Test
    void aSavedPickCarriesItsPictureSoTheCardRendersWithoutReopeningThePicker() {
        signedIn();

        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION),
                player(SeasonMarketType.TOP_SCORER, SCORER))));

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);
        assertThat(marketOf(summary, SeasonMarketType.COMPETITION_WINNER).myPick().imageUrl())
                .as("the picker is capped at fifty rows, so the client has no reliable way to look the "
                        + "logo up again for a pick made a month ago")
                .isEqualTo("https://media.example/teams/910001.png");
        assertThat(marketOf(summary, SeasonMarketType.TOP_SCORER).myPick().imageUrl())
                .as("photos of real people stay off until they are licensed, though the stored link is kept")
                .isNull();
    }

    @Test
    void aPickedPlayerCarriesHisPreviousSeasonLineEvenFromOutsideThePickersList() {
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current, history_synced_at)
                overriding system value values (910091, 910001, 2025, '2025-08-01', '2026-05-31', false, now())
                """);
        jdbcTemplate.update("""
                insert into player_statistics (season_id, team_id, player_id, appearances, goals, assists,
                                               updated_at)
                values (910091, 910001, 910001, 30, 12, null, now())
                """);
        signedIn();

        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION),
                player(SeasonMarketType.TOP_SCORER, SCORER))));

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);
        SeasonMarketView.Pick scorer = marketOf(summary, SeasonMarketType.TOP_SCORER).myPick();
        assertThat(scorer.previousSeasonLabel()).isEqualTo("25/26");
        assertThat(scorer.previousSeason().goals()).isEqualTo(12);
        assertThat(scorer.previousSeason().assists()).as("not reported is unknown, not zero").isNull();
        assertThat(scorer.previousSeason().cleanSheets()).as("line-ups of that season were not counted").isNull();
        assertThat(marketOf(summary, SeasonMarketType.COMPETITION_WINNER).myPick().previousSeasonLabel())
                .as("only a player pick carries the line").isNull();
    }

    @Test
    void aCupOffersSixMarketsBecauseItIsDecidedInAFinalAndRelegatesNobody() {
        signedIn();

        SeasonMarketView.Summary summary = marketService.markets(CUP);

        assertThat(summary.betsTotal())
                .as("a cup publishes no table at all, so the shape has to come from the competition type")
                .isEqualTo(6);
        assertThat(summary.markets()).extracting(SeasonMarketView::type)
                .contains(SeasonMarketType.COMPETITION_WINNER, SeasonMarketType.RUNNER_UP)
                .doesNotContain(SeasonMarketType.WORST_RELEGATED);
    }

    @Test
    void popularityIsHiddenWhilePicksAreOpenAndShowsUpOnceTheyClose() {
        signedIn();
        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION))));

        assertThat(marketOf(marketService.markets(LEAGUE), SeasonMarketType.COMPETITION_WINNER).distribution())
                .as("while picks are open a popularity bar is a copying aid, the same rule that hides "
                        + "other people's match bets until kickoff")
                .isNull();

        closePicks();

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);
        SeasonMarketView winner = marketOf(summary, SeasonMarketType.COMPETITION_WINNER);
        assertThat(winner.status()).isEqualTo(SeasonMarketView.Status.CLOSED);
        assertThat(winner.distribution().totalCount()).isEqualTo(1);
        assertThat(winner.distribution().options()).singleElement().satisfies(option -> {
            assertThat(option.candidate().id()).isEqualTo(CHAMPION);
            assertThat(option.candidate().name()).isEqualTo("Champion FC");
            assertThat(option.percent()).isEqualTo(100);
        });
        assertThat(marketOf(summary, SeasonMarketType.WORST_RELEGATED).distribution())
                .as("a market nobody picked has no bar to draw")
                .isNull();
    }

    private void closePicks() {
        jdbcTemplate.update("update seasons set start_date = (now() - interval '1 day')::date where id = 910001");
    }

    @Test
    void aVoidedMarketReadsAsResolvedWithNoResults() {
        signedIn();
        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION))));
        closePicks();
        for (SeasonMarketType type : SeasonMarketType.values()) {
            jdbcTemplate.update("insert into season_market_voids (league_api_id, season_year, market_type, "
                    + "voided_at) values (?, 2026, ?, now())", LEAGUE, type.name());
        }

        SeasonMarketView market = marketOf(marketService.markets(LEAGUE), SeasonMarketType.COMPETITION_WINNER);

        assertThat(market.status())
                .as("a market the data never decided is over, not waiting for a result that will not come")
                .isEqualTo(SeasonMarketView.Status.RESOLVED);
        assertThat(market.results()).isEmpty();
        assertThat(marketService.myCompetitions())
                .filteredOn(row -> row.leagueApiId() == LEAGUE)
                .singleElement()
                .extracting(SeasonMarketRow::resolved)
                .isEqualTo(true);
    }

    @Test
    void aMarketWithTwoWinnersListsAndFlagsBothOfThem() {
        signedIn();
        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.WORST_RELEGATED, RUNNER_UP))));
        closePicks();
        jdbcTemplate.update("""
                insert into season_market_results
                    (league_api_id, season_year, market_type, winning_team_api_id, resolved_at)
                values (?, 2026, 'WORST_RELEGATED', ?, now()), (?, 2026, 'WORST_RELEGATED', 910003, now())
                """, LEAGUE, RUNNER_UP, LEAGUE);

        SeasonMarketView market = marketOf(marketService.markets(LEAGUE), SeasonMarketType.WORST_RELEGATED);

        assertThat(market.status()).isEqualTo(SeasonMarketView.Status.RESOLVED);
        assertThat(market.results()).extracting(SeasonMarketView.Pick::id)
                .as("two sides went down, so the card has two results to show, in the order they were stored")
                .containsExactly(RUNNER_UP, 910003L);
        assertThat(market.distribution().options())
                .filteredOn(SeasonMarketView.Option::winner)
                .extracting(option -> option.candidate().id())
                .containsExactlyInAnyOrder(RUNNER_UP, 910003L);
    }

    @Test
    void theWinningCandidateJoinsTheBarEvenWhenNobodyBackedItAndMyOwnPickIsFlagged() {
        signedIn();
        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION))));
        closePicks();
        jdbcTemplate.update("""
                insert into season_market_results
                    (league_api_id, season_year, market_type, winning_team_api_id, resolved_at)
                values (?, 2026, 'COMPETITION_WINNER', 910003, now())
                """, LEAGUE);

        SeasonMarketView market = marketOf(marketService.markets(LEAGUE), SeasonMarketType.COMPETITION_WINNER);

        assertThat(market.distribution().options())
                .as("a bar that drops the winner because nobody backed it cannot show how the market ended")
                .extracting(option -> option.candidate().id())
                .containsExactly(CHAMPION, 910003L);
        assertThat(market.distribution().options())
                .filteredOn(SeasonMarketView.Option::winner)
                .singleElement()
                .satisfies(option -> {
                    assertThat(option.candidate().name()).isEqualTo("Surprise FC");
                    assertThat(option.count()).as("zero is a real count, not a reason to leave a row out").isZero();
                    assertThat(option.percent()).isZero();
                });
        assertThat(market.distribution().options())
                .filteredOn(SeasonMarketView.Option::me)
                .singleElement()
                .extracting(option -> option.candidate().id())
                .isEqualTo(CHAMPION);
    }

    @Test
    void savingTwiceUpdatesThePickInsteadOfTrippingTheUniqueIndex() {
        signedIn();
        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION))));

        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 910002L))));

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);
        assertThat(summary.betsPlaced()).isEqualTo(1);
        assertThat(marketOf(summary, SeasonMarketType.COMPETITION_WINNER).myPick().id()).isEqualTo(910002L);
    }

    @Test
    void aCandidateFromOutsideTheSeasonIsRefused() {
        signedIn();

        assertThatThrownBy(() -> commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 999999L)))))
                .isInstanceOf(InvalidPredictionException.class);
    }

    @Test
    void aTeamCannotBeUsedWhereAPlayerBelongs() {
        signedIn();

        assertThatThrownBy(() -> commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.TOP_SCORER, CHAMPION)))))
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("needs a player");
    }

    @Test
    void theSeasonLongTabCountsPicksPerCompetition() {
        signedIn();
        commandService.savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, CHAMPION))));

        List<SeasonMarketRow> rows = marketService.myCompetitions();

        SeasonMarketRow row = rows.stream()
                .filter(candidate -> candidate.leagueApiId() == LEAGUE)
                .findFirst()
                .orElseThrow();
        assertThat(row.betsPlaced()).isEqualTo(1);
        assertThat(row.betsTotal()).isEqualTo(6);
        assertThat(row.seasonYear()).isEqualTo(2026);
        assertThat(row.deadline()).as("picks close when the season starts").isNotNull();
    }

    @Test
    void aCompetitionNobodyHasPickedYetReportsZero() {
        signedIn();

        assertThat(marketService.myCompetitions())
                .filteredOn(row -> row.leagueApiId() == LEAGUE)
                .singleElement()
                .extracting(SeasonMarketRow::betsPlaced)
                .isEqualTo(0);
    }

    private static SeasonMarketView marketOf(SeasonMarketView.Summary summary, SeasonMarketType type) {
        return summary.markets().stream()
                .filter(market -> market.type() == type)
                .findFirst()
                .orElseThrow();
    }
}
