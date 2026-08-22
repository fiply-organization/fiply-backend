package com.typer.predictions.internal;

import com.typer.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
@Sql("/db/profile-stats-seed.sql")
class ProfileStatsIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("97e00000-0000-0000-0000-000000000001");
    private static final long STATS_LEAGUE = 970001L;
    private static final long STATS_CUP = 970002L;

    @Autowired
    ProfileStatsService profileStatsService;

    @Autowired
    PredictionQueryService predictionQueryService;

    @BeforeEach
    void signIn() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(PLAYER.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void statsCountEveryBetButScoreOnlyTheSettledOnes() {
        ProfileStats stats = profileStatsService.stats();

        assertThat(stats.predictions()).as("seven bets placed in total").isEqualTo(7);
        assertThat(stats.points()).isEqualTo(9);
        assertThat(stats.accuracy())
                .as("three hits out of five settled bets; the VOID and the PENDING one are out of it")
                .isEqualTo(0.6, within(1e-9));
    }

    @Test
    void competitionAccuracyMergesMatchBetsWithSeasonMarkets() {
        List<CompetitionAccuracy> rows = profileStatsService.competitionAccuracy().stream()
                .filter(row -> row.competitionApiId() == STATS_LEAGUE || row.competitionApiId() == STATS_CUP)
                .toList();

        assertThat(rows).extracting(CompetitionAccuracy::competitionApiId)
                .as("the better competition comes first")
                .containsExactly(STATS_LEAGUE, STATS_CUP);

        CompetitionAccuracy league = rows.getFirst();
        assertThat(league.name()).isEqualTo("Stats League");
        assertThat(league.predictions())
                .as("three settled match bets plus one settled season market")
                .isEqualTo(4);
        assertThat(league.accuracy()).isEqualTo(0.75, within(1e-9));

        CompetitionAccuracy cup = rows.get(1);
        assertThat(cup.predictions()).as("the pending bet does not count").isEqualTo(1);
        assertThat(cup.accuracy()).isZero();
    }

    @Test
    void historyWalksTheMatchesByKickoffNotByWhenTheBetWasPlaced() {
        PredictionHistory firstPage = predictionQueryService.history(2, null);

        assertThat(firstPage.rows()).extracting(CompetitionFixture::fixtureId)
                .as("all three bets were placed in the same instant, so only kickoff can order them")
                .containsExactly(970201L, 970102L);
        assertThat(firstPage.nextCursor()).isNotNull();

        PredictionHistory secondPage = predictionQueryService.history(2, firstPage.nextCursor());

        assertThat(secondPage.rows()).extracting(CompetitionFixture::fixtureId).containsExactly(970101L);
        assertThat(secondPage.nextCursor()).as("nothing older left").isNull();
        assertThat(secondPage.rows().getFirst().prediction().betsPlaced())
                .as("the card carries my own summary for that match")
                .isEqualTo(2);
    }
}
