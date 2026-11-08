package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.football.FixtureStatus;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/distribution-seed.sql")
class LiveFixtureIntegrationTest {

    private static final long FIXTURE = 950001L;
    private static final UUID ONLOOKER = UUID.fromString("95e00000-0000-0000-0000-000000000009");

    @Autowired
    LiveFixtureService liveFixtureService;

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
    void answersWhatTheFourSeparateReadsWouldTogether() {
        LiveFixture live = liveFixtureService.live(FIXTURE);

        assertThat(live.fixture().apiId()).isEqualTo(FIXTURE);
        assertThat(live.fixture().status()).isEqualTo(FixtureStatus.LIVE);
        assertThat(live.fixture().goalsHome()).isEqualTo(1);
        assertThat(live.fixture().goalsAway()).isZero();
        assertThat(live.events()).hasSize(1);
        assertThat(live.events().getFirst().minute()).isEqualTo(12);
        assertThat(live.stats()).isNotNull();
        assertThat(live.distribution()).isEqualTo(distributionService.distribution(FIXTURE, null));
        assertThat(live.distribution().locked()).isTrue();
    }

    @Test
    void aMatchWeDoNotHaveIsNotFound() {
        assertThatThrownBy(() -> liveFixtureService.live(999_999L))
                .isInstanceOf(FixtureNotFoundException.class);
    }
}
