package com.fiply.football.internal.client.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ApiFootballPropertiesTest {

    private static final int PLAYERS_PAGE_SIZE = 20;
    private static final int PLAYERS_PER_REAL_LEAGUE = 550;
    private static final int CLUBS_IN_A_CONFERENCE_LEAGUE_SEASON = 165;
    private static final int PLAYERS_PER_CUP_CLUB = 18;
    private static final int PRO_PLAN_REQUESTS_PER_MINUTE = 300;

    private ApiFootballProperties defaults() {
        return new ApiFootballProperties(null, null, null, null, null, null);
    }

    @Test
    void maxPages_coversAFullSeasonOfPlayersInARealLeague() {
        int pagesNeeded = (PLAYERS_PER_REAL_LEAGUE + PLAYERS_PAGE_SIZE - 1) / PLAYERS_PAGE_SIZE;

        assertThat(defaults().maxPages()).isGreaterThanOrEqualTo(pagesNeeded);
    }

    @Test
    void maxPages_coversACupSeasonWithItsQualifiers() {
        int pagesNeeded = (CLUBS_IN_A_CONFERENCE_LEAGUE_SEASON * PLAYERS_PER_CUP_CLUB + PLAYERS_PAGE_SIZE - 1)
                / PLAYERS_PAGE_SIZE;

        assertThat(defaults().maxPages()).isGreaterThanOrEqualTo(pagesNeeded);
    }

    @Test
    void blankConfigurationFallsBackToTheLiveApi() {
        ApiFootballProperties properties = defaults();

        assertThat(properties.baseUrl()).isEqualTo("https://v3.football.api-sports.io");
        assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(15));
        assertThat(properties.hasKey()).isFalse();
    }

    @Test
    void nonPositiveMaxPagesIsTreatedAsUnset() {
        assertThat(new ApiFootballProperties("key", null, null, null, 0, null).maxPages())
                .isEqualTo(defaults().maxPages());
    }

    @Test
    void defaultPacingStaysUnderTheProPlanMinuteLimit() {
        long requestsPerMinute = Duration.ofMinutes(1).toMillis() / defaults().minRequestInterval().toMillis();

        assertThat(requestsPerMinute).isLessThan(PRO_PLAN_REQUESTS_PER_MINUTE);
    }

    @Test
    void pacingCanBeDisabledButNeverGoesBackwards() {
        assertThat(new ApiFootballProperties(null, null, null, null, null, Duration.ZERO).minRequestInterval())
                .isZero();
        assertThat(new ApiFootballProperties(null, null, null, null, null, Duration.ofMillis(-5)).minRequestInterval())
                .isEqualTo(defaults().minRequestInterval());
    }
}
