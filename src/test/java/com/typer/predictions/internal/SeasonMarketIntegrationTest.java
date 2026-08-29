package com.typer.predictions.internal;

import com.typer.IntegrationTest;
import com.typer.shared.game.SeasonMarketType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/season-markets-seed.sql")
class SeasonMarketIntegrationTest {

    private static final long LEAGUE = 910001L;
    private static final long CHAMPION = 910001L;
    private static final long SCORER = 910001L;
    private static final UUID PICKER = UUID.fromString("91e00000-0000-0000-0000-000000000001");

    @Autowired
    SeasonMarketService marketService;

    @Autowired
    SeasonPredictionCommandService commandService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from user_predictions where league_api_id = ?", LEAGUE);
        jdbcTemplate.update("update standings set group_label = null where season_id = 910001");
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
    void aLeagueWithATableOffersAllSixMarketsAndTheDeadlineIsTheFirstKickoff() {
        signedIn();

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);

        assertThat(summary.betsTotal()).isEqualTo(6);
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
                .doesNotContain(SeasonMarketType.COMPETITION_WINNER, SeasonMarketType.WORST_RELEGATED);
    }

    @Test
    void picksCloseWhenTheSeasonStartsNotWhenOurOldestSyncedMatchWas() {
        signedIn();

        SeasonMarketView.Summary summary = marketService.markets(LEAGUE);

        assertThat(summary.deadline().toLocalTime())
                .as("a season start is a date, so the deadline lands on midnight rather than on some kickoff")
                .isEqualTo(java.time.LocalTime.MIDNIGHT);
        assertThat(summary.deadline())
                .as("the seeded season starts in ten days while its only fixture kicks off in seven, so a "
                        + "deadline taken from fixtures would be earlier. The sync window holds a rolling few "
                        + "days, which would put that deadline permanently in the past and close every market")
                .isAfter(java.time.OffsetDateTime.now().plusDays(8));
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
        assertThat(row.deadline()).as("picks close when the season's first match kicks off").isNotNull();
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
