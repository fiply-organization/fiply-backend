package com.fiply.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicHealthControllerTest {

    private static final Instant NOW = Instant.parse("2026-10-19T12:00:00Z");

    private final HealthEndpoint healthEndpoint = mock(HealthEndpoint.class);
    private final Clock clock = mock(Clock.class);
    private final PublicHealthController controller = new PublicHealthController(healthEndpoint, clock);

    @Test
    void anythingButUpTurnsTheMonitorRedWithoutSayingWhy() {
        when(clock.instant()).thenReturn(NOW);
        when(healthEndpoint.healthForPath(PublicHealthController.GROUP)).thenReturn(null);

        var response = controller.health();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody().status()).isEqualTo("DOWN");
    }

    @Test
    void aResultIsReusedForTenSecondsSoAFloodOfCallsDoesNotReachTheDatabase() {
        when(healthEndpoint.healthForPath(PublicHealthController.GROUP)).thenReturn(null);
        when(clock.instant()).thenReturn(NOW, NOW.plusSeconds(5), NOW.plusSeconds(9), NOW.plusSeconds(10));

        controller.health();
        controller.health();
        controller.health();
        verify(healthEndpoint, times(1)).healthForPath(PublicHealthController.GROUP);

        controller.health();
        verify(healthEndpoint, times(2)).healthForPath(PublicHealthController.GROUP);
    }
}
