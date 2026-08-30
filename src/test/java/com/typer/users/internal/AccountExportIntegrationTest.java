package com.typer.users.internal;

import com.typer.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/account-deletion-seed.sql")
class AccountExportIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("99e00000-0000-0000-0000-000000000001");

    @Autowired
    AccountExportService accountExportService;

    @BeforeEach
    void signedIn() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(PLAYER.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void everyModuleThatKeepsSomethingAboutThePlayerContributesItsOwnSection() {
        AccountExport export = accountExportService.export();

        assertThat(export.account().id()).isEqualTo(PLAYER.toString());
        assertThat(export.account().email()).isNotBlank();
        assertThat(export.account().language()).isEqualTo("EN");
        assertThat(export.exportedAt()).isNotNull();
        assertThat(export.data())
                .as("users cannot reach into any of them, so every module holding something about the "
                        + "player hands its own slice in")
                .containsKeys("predictions", "groups", "achievements", "rank", "notifications");
    }

    @Test
    void aSectionWithNothingToSayStillAppears() {
        AccountExport export = accountExportService.export();

        assertThat(export.data().get("predictions"))
                .as("an empty list is an answer; a missing key would look like a bug in the export")
                .isInstanceOf(List.class);
    }
}
