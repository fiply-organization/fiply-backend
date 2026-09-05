package com.typer.football.internal;

import com.typer.IntegrationTest;
import com.typer.football.CompetitionInfo;
import com.typer.football.FootballApi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/season-markets-seed.sql")
class CompetitionShapeIntegrationTest {

    private static final long LEAGUE = 910001L;
    private static final long CUP = 910002L;

    @Autowired
    FootballApi footballApi;

    private CompetitionInfo competition(long apiId) {
        return footballApi.competitions().stream()
                .filter(competition -> competition.apiId() == apiId)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aLeagueWithAPublishedTableHasOneAndNoBracket() {
        CompetitionInfo league = competition(LEAGUE);

        assertThat(league.hasTable()).isTrue();
        assertThat(league.hasKnockout())
                .as("its rounds are league rounds, so there is no knockout tab to offer")
                .isFalse();
    }

    @Test
    void aCupHasABracketFromItsRoundsAndNoTableAtAll() {
        CompetitionInfo cup = competition(CUP);

        assertThat(cup.hasKnockout())
                .as("the provider types the Champions League as a League, so the tab set cannot come "
                        + "from type; it comes from the rounds the fixtures actually carry")
                .isTrue();
        assertThat(cup.hasTable()).isFalse();
    }
}
