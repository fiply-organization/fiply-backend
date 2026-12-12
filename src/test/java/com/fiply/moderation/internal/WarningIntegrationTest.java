package com.fiply.moderation.internal;

import com.fiply.IntegrationTest;
import com.fiply.config.mail.MailQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/moderation-seed.sql")
class WarningIntegrationTest {

    private static final UUID ALA = UUID.fromString("40de0000-0000-0000-0000-000000000001");
    private static final UUID BARTEK = UUID.fromString("40de0000-0000-0000-0000-000000000002");
    private static final UUID DELETED = UUID.fromString("40de0000-0000-0000-0000-000000000004");

    @Autowired
    WarningService warningService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    MailQueue mailQueue;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from player_warnings where user_id::text like '40de%'");
    }

    private void signedInAs(UUID userId) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
    }

    @Test
    void aWarnedPlayerSeesTheWarningUntilTheyConfirmIt() {
        signedInAs(ALA);
        WarningService.WarningView given = warningService.warn(BARTEK, "  Stop the spam.  ", null);

        signedInAs(BARTEK);
        assertThat(warningService.myWarnings()).singleElement().satisfies(warning -> {
            assertThat(warning.message()).isEqualTo("Stop the spam.");
            assertThat(warning.acknowledgedAt()).isNull();
        });

        warningService.acknowledge(given.id());
        warningService.acknowledge(given.id());

        assertThat(warningService.myWarnings()).singleElement()
                .satisfies(warning -> assertThat(warning.acknowledgedAt()).isNotNull());
        signedInAs(ALA);
        assertThatThrownBy(() -> warningService.acknowledge(given.id()))
                .as("only the warned player confirms their own warning")
                .isInstanceOf(WarningNotFoundException.class);
    }

    @Test
    void aGoneAccountCannotBeWarnedAndADeletedOneLeavesNoWarningsBehind() {
        signedInAs(ALA);
        assertThatThrownBy(() -> warningService.warn(DELETED, "Too late", null))
                .isInstanceOf(UnknownPlayerException.class);
        warningService.warn(BARTEK, "First", null);

        assertThat(warningService.forget(BARTEK)).isEqualTo(1);
        assertThat(warningService.warningsOf(BARTEK)).isEmpty();
    }
}
