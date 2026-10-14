package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/player-history-seed.sql")
class PlayerHistoryIntegrationTest {

    private static final UUID VIEWER = UUID.fromString("9c000000-0000-0000-0000-000000000001");
    private static final UUID PEER = UUID.fromString("9c000000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("9c000000-0000-0000-0000-000000000003");
    private static final long HISTORY_LEAGUE = 973001L;

    @Autowired
    PredictionQueryService predictionQueryService;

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
    void comparingASeasonListsEveryFinishedMatchWithBothSidesBets() {
        signedInAs(VIEWER);

        PredictionHistory sheet = predictionQueryService.comparedFixtures(PEER, HISTORY_LEAGUE, 2026, null, null);

        assertThat(sheet.rows()).extracting(CompetitionFixture::fixtureId)
                .as("finished matches only, newest first, including one nobody bet on")
                .containsExactly(973102L, 973101L, 973103L);
        assertThat(sheet.total()).isEqualTo(3);
        CompetitionFixture both = sheet.rows().get(1);
        assertThat(both.bets()).extracting(PredictionResultView.BetResult::predicted).containsExactly("2:1");
        assertThat(both.viewerBets()).extracting(PredictionResultView.BetResult::predicted).containsExactly("1:1");
        CompetitionFixture theirsOnly = sheet.rows().getFirst();
        assertThat(theirsOnly.bets()).hasSize(1);
        assertThat(theirsOnly.viewerBets()).as("the viewer skipped this one").isEmpty();
        CompetitionFixture nobody = sheet.rows().getLast();
        assertThat(nobody.bets()).isEmpty();
        assertThat(nobody.viewerBets()).isEmpty();
        assertThat(nobody.prediction().betsPlaced()).isZero();
    }

    @Test
    void theComparisonSheetPagesWithItsOwnCursor() {
        signedInAs(VIEWER);

        PredictionHistory first = predictionQueryService.comparedFixtures(PEER, HISTORY_LEAGUE, 2026, 2, null);
        PredictionHistory second = predictionQueryService.comparedFixtures(PEER, HISTORY_LEAGUE, 2026, 2,
                first.nextCursor());

        assertThat(first.rows()).extracting(CompetitionFixture::fixtureId).containsExactly(973102L, 973101L);
        assertThat(second.rows()).extracting(CompetitionFixture::fixtureId).containsExactly(973103L);
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    void aStrangersSeasonCannotBeCompared() {
        signedInAs(VIEWER);

        assertThatThrownBy(() -> predictionQueryService.comparedFixtures(STRANGER, HISTORY_LEAGUE, 2026, null, null))
                .isInstanceOf(UserNotVisibleException.class);
    }

    @Test
    void myOwnHistoryCanLeaveOutTheMatchesStillToBePlayed() {
        signedInAs(PEER);

        PredictionHistory everything = predictionQueryService.history(null, null, null, null, null);
        PredictionHistory started = predictionQueryService.history(null, null, true, null, null);

        assertThat(everything.total()).isEqualTo(4);
        assertThat(started.rows()).extracting(CompetitionFixture::fixtureId)
                .as("Sunday's match has not kicked off yet")
                .containsExactly(973201L, 973102L, 973101L);
        assertThat(started.total()).isEqualTo(3);
        assertThat(started.rows().getFirst().viewerBets()).as("my own history compares with nobody").isNull();
    }

    @Test
    void theCompetitionFilterNarrowsTheListAndItsTotal() {
        signedInAs(PEER);

        PredictionHistory history = predictionQueryService.history(HISTORY_LEAGUE, null, true, null, null);

        assertThat(history.rows()).extracting(CompetitionFixture::fixtureId)
                .containsExactly(973102L, 973101L);
        assertThat(history.total()).isEqualTo(2);
    }

    @Test
    void aSeasonNarrowsTheListToOneCompetitionSeason() {
        signedInAs(PEER);

        assertThat(predictionQueryService.history(HISTORY_LEAGUE, 2026, true, null, null).rows())
                .extracting(CompetitionFixture::fixtureId)
                .containsExactly(973102L, 973101L);
        assertThat(predictionQueryService.history(HISTORY_LEAGUE, 2025, true, null, null).rows())
                .as("the player bet on nothing in the season before")
                .isEmpty();
    }

    @Test
    void theHistoryPagesWithAnOpaqueCursor() {
        signedInAs(PEER);

        PredictionHistory first = predictionQueryService.history(null, null, true, 2, null);
        PredictionHistory second = predictionQueryService.history(null, null, true, 2, first.nextCursor());

        assertThat(first.rows()).extracting(CompetitionFixture::fixtureId).containsExactly(973201L, 973102L);
        assertThat(second.rows()).extracting(CompetitionFixture::fixtureId).containsExactly(973101L);
        assertThat(second.nextCursor()).isNull();
    }
}
