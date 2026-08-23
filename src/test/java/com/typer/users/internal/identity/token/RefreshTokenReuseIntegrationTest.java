package com.typer.users.internal.identity.token;

import com.typer.TestcontainersConfiguration;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
class RefreshTokenReuseIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("93e00000-0000-0000-0000-000000000001");

    @Autowired
    RefreshTokenService refreshTokenService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void givenAPlayer() {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'reuse', 'reuse@example.com', 'USER', 'ACTIVE', 0, now(), now())
                on conflict (id) do nothing
                """, PLAYER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from refresh_tokens where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    private int activeTokens() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where user_id = ? and revoked_at is null",
                Integer.class, PLAYER);
        return count == null ? 0 : count;
    }

    @Test
    void reusingARotatedTokenRevokesTheWholeFamilyForReal() {
        String stolen = refreshTokenService.issue(PLAYER);
        refreshTokenService.rotate(stolen);
        assertThat(activeTokens()).as("rotation leaves exactly the successor alive").isEqualTo(1);

        assertThatThrownBy(() -> refreshTokenService.rotate(stolen))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(activeTokens())
                .as("the revocation has to survive the exception that reports the theft, "
                        + "otherwise the thief is refused once and the family keeps working")
                .isZero();
    }

    @Test
    void anHonestRotationStillLeavesTheSuccessorUsable() {
        String first = refreshTokenService.issue(PLAYER);

        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(first);
        RefreshTokenService.Rotation second = refreshTokenService.rotate(rotation.refreshToken());

        assertThat(second.userId()).isEqualTo(PLAYER);
        assertThat(activeTokens()).isEqualTo(1);
    }
}
