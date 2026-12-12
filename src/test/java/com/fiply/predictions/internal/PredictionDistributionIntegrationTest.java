package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/distribution-seed.sql")
class PredictionDistributionIntegrationTest {

    private static final long FIXTURE = 950001L;
    private static final UUID ONLOOKER = UUID.fromString("95e00000-0000-0000-0000-000000000009");

    @Autowired
    PredictionDistributionService distributionService;

    @BeforeEach
    void signedIn() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(ONLOOKER.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void signedOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aggregatesEveryMarketStraightFromTheDatabase() {
        PredictionDistribution distribution = distributionService.distribution(FIXTURE, null);

        assertThat(distribution.locked()).isTrue();

        PredictionDistribution.MarketDistribution exact = market(distribution, BetType.EXACT_SCORE);
        assertThat(exact.totalCount()).isEqualTo(10L);
        assertThat(exact.options()).hasSize(3);
        assertThat(exact.options().getFirst().homeGoals()).isEqualTo(3);
        assertThat(exact.options().getFirst().awayGoals()).isEqualTo(1);
        assertThat(exact.options().getFirst().count()).isEqualTo(5L);
        assertThat(exact.options().getFirst().percent()).isEqualTo(50);

        PredictionDistribution.MarketDistribution scorer = market(distribution, BetType.SCORER);
        assertThat(scorer.totalCount()).isEqualTo(10L);
        assertThat(scorer.options().getFirst().player().id()).isEqualTo(940001L);
        assertThat(scorer.options().getFirst().count()).isEqualTo(6L);

        PredictionDistribution.MarketDistribution cards = market(distribution, BetType.CARDS);
        assertThat(cards.totalCount()).isEqualTo(10L);
        assertThat(cards.options().getFirst().cardsBucket()).isEqualTo(CardsBucket.ONE_TO_FOUR);
        assertThat(cards.options().getFirst().count()).isEqualTo(7L);
    }

    @Test
    void marksWhatTheLiveMatchCurrentlySays() {
        PredictionDistribution distribution = distributionService.distribution(FIXTURE, null);

        assertThat(liveOption(market(distribution, BetType.EXACT_SCORE)).homeGoals())
                .as("the match stands at 1:0 right now")
                .isEqualTo(1);
        assertThat(liveOption(market(distribution, BetType.SCORER)).player().id())
                .as("940002 has already scored and is listed second")
                .isEqualTo(940002L);
        assertThat(market(distribution, BetType.CARDS).options())
                .as("no cards have been shown, so the old NONE and the new ZERO_TO_ONE are both true")
                .filteredOn(PredictionDistribution.MarketOption::live)
                .extracting(PredictionDistribution.MarketOption::cardsBucket)
                .containsExactly(CardsBucket.NONE, CardsBucket.ZERO_TO_ONE);
    }

    @Test
    void marketNobodyBetOnDoesNotShowUp() {
        PredictionDistribution distribution = distributionService.distribution(FIXTURE, null);

        assertThat(distribution.markets())
                .extracting(PredictionDistribution.MarketDistribution::betType)
                .containsExactly(BetType.EXACT_SCORE, BetType.SCORER, BetType.CARDS);
    }

    private static PredictionDistribution.MarketOption liveOption(PredictionDistribution.MarketDistribution market) {
        return market.options().stream()
                .filter(PredictionDistribution.MarketOption::live)
                .findFirst()
                .orElseThrow();
    }

    private static PredictionDistribution.MarketDistribution market(PredictionDistribution distribution, BetType type) {
        return distribution.markets().stream()
                .filter(entry -> entry.betType() == type)
                .findFirst()
                .orElseThrow();
    }
}
