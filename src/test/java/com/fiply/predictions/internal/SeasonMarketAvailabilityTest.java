package com.fiply.predictions.internal;

import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonMarketAvailabilityTest {

    private static final OffsetDateTime START = OffsetDateTime.parse("2026-07-08T18:00:00Z");

    @Test
    void aEuropeanCompetitionNeverOffersTheRelegationMarketEvenBeforeItsTableIsPublished() {
        CompetitionPort.SeasonView championsLeagueInJuly = new CompetitionPort.SeasonView(
                2026, "26/27", START, true, true, false, true, null, null, false);

        assertThat(SeasonMarketAvailability.offeredFor(championsLeagueInJuly))
                .as("before the league phase table exists the provider's League type still suggests a "
                        + "relegation zone, and a pick made then would stay pending forever once the table "
                        + "shows there is none; the worst side of the league phase has its own market")
                .doesNotContain(SeasonMarketType.WORST_RELEGATED)
                .contains(SeasonMarketType.LEAGUE_PHASE_LAST);
    }

    @Test
    void aDomesticLeagueWithARelegationZoneOffersTheRelegationMarket() {
        CompetitionPort.SeasonView domesticLeague = new CompetitionPort.SeasonView(
                2026, "26/27", START, true, true, false, false, null, null, false);

        assertThat(SeasonMarketAvailability.offeredFor(domesticLeague))
                .contains(SeasonMarketType.WORST_RELEGATED)
                .doesNotContain(SeasonMarketType.LEAGUE_PHASE_LAST);
    }
}
