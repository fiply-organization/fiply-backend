package com.fiply.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicHealthControllerTest {

    private final HealthEndpoint healthEndpoint = mock(HealthEndpoint.class);
    private final PublicHealthController controller = new PublicHealthController(healthEndpoint);

    @Test
    void anythingButUpTurnsTheMonitorRedWithoutSayingWhy() {
        when(healthEndpoint.healthForPath(PublicHealthController.GROUP)).thenReturn(null);

        var response = controller.health();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody().status()).isEqualTo("DOWN");
    }
}
