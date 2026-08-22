package com.typer.predictions.internal;

import com.typer.TestcontainersConfiguration;
import com.typer.shared.game.BetType;
import com.typer.shared.game.CardsBucket;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
@Sql("/db/distribution-seed.sql")
class PredictionDistributionIntegrationTest {

    private static final long FIXTURE = 950001L;

    @Autowired
    PredictionDistributionService distributionService;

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
        assertThat(cards.options().getFirst().cardsBucket()).isEqualTo(CardsBucket.UNDER_3);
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
                .as("no cards have been shown, so the NONE bucket is the true one")
                .filteredOn(PredictionDistribution.MarketOption::live)
                .singleElement()
                .extracting(PredictionDistribution.MarketOption::cardsBucket)
                .isEqualTo(CardsBucket.NONE);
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
