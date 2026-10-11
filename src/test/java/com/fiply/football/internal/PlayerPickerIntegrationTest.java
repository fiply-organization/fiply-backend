package com.fiply.football.internal;

import com.fiply.IntegrationTest;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/picker-seed.sql")
class PlayerPickerIntegrationTest {

    private static final long LEAGUE = 910041L;
    private static final long KEEPER_BUSY = 910041L;
    private static final long KEEPER_WALL = 910042L;
    private static final long BACK_SOLID = 910043L;
    private static final long FORWARD_SHARP = 910044L;

    @Autowired
    FootballApi footballApi;

    @Test
    void theGoalkeeperMarketOffersOnlyGoalkeepersMostCleanSheetsFirst() {
        assertThat(footballApi.competitionPlayers(LEAGUE, null, SeasonMarketType.MOST_CLEAN_SHEETS_GK))
                .extracting(PlayerCandidate::apiId)
                .as("a forward with no goals conceded would top a picker that ignored positions")
                .containsExactly(KEEPER_WALL, KEEPER_BUSY);
    }

    @Test
    void theDefenderMarketOffersOnlyDefenders() {
        assertThat(footballApi.competitionPlayers(LEAGUE, null, SeasonMarketType.MOST_CLEAN_SHEETS_DEF))
                .extracting(PlayerCandidate::apiId)
                .containsExactly(BACK_SOLID);
    }

    @Test
    void theScorerMarketRanksByGoalsAcrossEveryPosition() {
        assertThat(footballApi.competitionPlayers(LEAGUE, null, SeasonMarketType.TOP_SCORER))
                .extracting(PlayerCandidate::apiId)
                .startsWith(FORWARD_SHARP, BACK_SOLID);
    }

    @Test
    void theSearchStillNarrowsAMarketsCandidates() {
        assertThat(footballApi.competitionPlayers(LEAGUE, "busy", SeasonMarketType.MOST_CLEAN_SHEETS_GK))
                .extracting(PlayerCandidate::apiId)
                .containsExactly(KEEPER_BUSY);
    }
}
