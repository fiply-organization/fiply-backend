package com.typer.predictions.internal;

import com.typer.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
@Sql("/db/ranking-seed.sql")
class PredictionComparisonSecurityIntegrationTest {

    private static final long FIXTURE = 920001L;
    private static final UUID KAROL = UUID.fromString("93e00000-0000-0000-0000-000000000001");
    private static final UUID PATRYK = UUID.fromString("93e00000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("93e00000-0000-0000-0000-000000000003");

    @Autowired
    PredictionComparisonService comparisonService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("update fixtures set kickoff_at = now() - interval '3 hours' where api_id = ?", FIXTURE);
    }

    private void signedInAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private void matchHasNotStartedYet() {
        jdbcTemplate.update("update fixtures set kickoff_at = now() + interval '2 hours', "
                + "status = 'UPCOMING', api_status = 'NS' where api_id = ?", FIXTURE);
    }

    @Test
    void groupMateBetsAreVisibleOnceTheMatchHasStarted() {
        signedInAs(KAROL);

        PredictionComparison comparison = comparisonService.compare(FIXTURE, PATRYK);

        assertThat(comparison.left().userId()).isEqualTo(PATRYK);
        assertThat(comparison.left().login()).isEqualTo("patryk");
        assertThat(comparison.left().points()).isEqualTo(4);
        assertThat(comparison.right().userId()).isEqualTo(KAROL);
        assertThat(comparison.rows()).isNotEmpty();
    }

    @Test
    void beforeKickoffNobodyMaySeeAnotherPlayerBetsEvenInsideTheSameGroup() {
        matchHasNotStartedYet();
        signedInAs(KAROL);

        assertThatThrownBy(() -> comparisonService.compare(FIXTURE, PATRYK))
                .as("copying a group mate's bet before kickoff would break the game")
                .isInstanceOf(PredictionsNotVisibleException.class);
    }

    @Test
    void betsOfSomeoneOutsideMyGroupsStayHiddenAfterKickoffToo() {
        signedInAs(KAROL);

        assertThatThrownBy(() -> comparisonService.compare(FIXTURE, STRANGER))
                .isInstanceOf(UserNotVisibleException.class);
    }

    @Test
    void theStrangerCannotReachIntoMyGroupEither() {
        signedInAs(STRANGER);

        assertThatThrownBy(() -> comparisonService.compare(FIXTURE, KAROL))
                .isInstanceOf(UserNotVisibleException.class);
    }
}
