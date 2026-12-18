package com.fiply.users.internal.identity.token;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class RefreshTokenReuseIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("93e00000-0000-0000-0000-000000000001");

    @Autowired
    RefreshTokenService refreshTokenService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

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
        String stolen = refreshTokenService.issue(PLAYER).raw();
        RefreshTokenService.Rotation successor = refreshTokenService.rotate(stolen);
        refreshTokenService.rotate(successor.refreshToken());
        assertThat(activeTokens()).as("rotation leaves exactly the newest token alive").isEqualTo(1);

        assertThatThrownBy(() -> refreshTokenService.rotate(stolen))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(activeTokens())
                .as("the revocation has to survive the exception that reports the theft, "
                        + "otherwise the thief is refused once and the family keeps working")
                .isZero();
    }

    @Test
    void aBurstOfRefreshesWithOneTokenAllGetTheSameSuccessor() {
        String first = refreshTokenService.issue(PLAYER).raw();
        RefreshTokenService.Rotation answered = refreshTokenService.rotate(first);

        RefreshTokenService.Rotation retried = refreshTokenService.rotate(first);
        RefreshTokenService.Rotation retriedAgain = refreshTokenService.rotate(first);

        assertThat(retried.refreshToken()).isEqualTo(answered.refreshToken());
        assertThat(retriedAgain.sessionId()).isEqualTo(answered.sessionId());
        assertThat(activeTokens()).as("whichever answer the app stored still works").isEqualTo(1);
        assertThat(refreshTokenService.rotate(answered.refreshToken()).userId()).isEqualTo(PLAYER);
    }

    @Test
    void retryingARotationWhoseCachedAnswerIsGoneStillKeepsTheSessionAlive() {
        String first = refreshTokenService.issue(PLAYER).raw();
        RefreshTokenService.Rotation lost = refreshTokenService.rotate(first);
        redis.delete("auth:refresh-successor:" + jdbcTemplate.queryForObject(
                "select id from refresh_tokens where rotated_to = ?", UUID.class, lost.sessionId()));

        RefreshTokenService.Rotation retried = refreshTokenService.rotate(first);

        assertThat(retried.sessionId()).isNotEqualTo(lost.sessionId());
        assertThat(activeTokens()).as("the retry replaces the successor the client never stored").isEqualTo(1);
        assertThatThrownBy(() -> refreshTokenService.rotate(lost.refreshToken()))
                .as("the replaced successor is dead, and showing it up counts as reuse")
                .isInstanceOf(InvalidCredentialsException.class);
        assertThat(activeTokens()).isZero();
    }

    @Test
    void aLostAnswerShownUpHoursLaterEndsOnlyThatDevicesSession() {
        String otherDevice = refreshTokenService.issue(PLAYER).raw();
        String first = refreshTokenService.issue(PLAYER).raw();
        RefreshTokenService.Rotation lost = refreshTokenService.rotate(first);
        jdbcTemplate.update("update refresh_tokens set revoked_at = now() - interval '20 hours' "
                + "where user_id = ? and rotated_to = ?", PLAYER, lost.sessionId());

        assertThatThrownBy(() -> refreshTokenService.rotate(first))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(jdbcTemplate.queryForObject("select revoked_at is not null from refresh_tokens where id = ?",
                Boolean.class, lost.sessionId()))
                .as("the successor the app never stored is gone, and the refusal did not roll that back")
                .isTrue();
        assertThat(activeTokens()).isEqualTo(1);
        assertThat(refreshTokenService.rotate(otherDevice).userId())
                .as("signing in again on one phone must not sign the player out of the others")
                .isEqualTo(PLAYER);
    }

    @Test
    void aDeviceSignedOutByTheftDetectionDoesNotSignThePlayerOutAgainWithItsDeadToken() {
        String tablet = refreshTokenService.issue(PLAYER).raw();
        String stolen = refreshTokenService.issue(PLAYER).raw();
        RefreshTokenService.Rotation successor = refreshTokenService.rotate(stolen);
        refreshTokenService.rotate(successor.refreshToken());
        assertThatThrownBy(() -> refreshTokenService.rotate(stolen))
                .isInstanceOf(InvalidCredentialsException.class);
        String signedInAgain = refreshTokenService.issue(PLAYER).raw();

        assertThatThrownBy(() -> refreshTokenService.rotate(tablet))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(activeTokens()).as("the tablet's token was ended on purpose, so it ends nothing else").isEqualTo(1);
        assertThat(refreshTokenService.rotate(signedInAgain).userId()).isEqualTo(PLAYER);
    }

    @Test
    void aTokenShownAfterSignOutIsRefusedWithoutTouchingOtherDevices() {
        String otherDevice = refreshTokenService.issue(PLAYER).raw();
        String signedOut = refreshTokenService.issue(PLAYER).raw();
        refreshTokenService.revoke(signedOut);

        assertThatThrownBy(() -> refreshTokenService.rotate(signedOut))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(activeTokens()).isEqualTo(1);
        assertThat(refreshTokenService.rotate(otherDevice).userId()).isEqualTo(PLAYER);
    }

    @Test
    void aLostAnswerShownUpAgainAfterItsSessionEndedTouchesNoOtherDevice() {
        String otherDevice = refreshTokenService.issue(PLAYER).raw();
        String first = refreshTokenService.issue(PLAYER).raw();
        RefreshTokenService.Rotation lost = refreshTokenService.rotate(first);
        jdbcTemplate.update("update refresh_tokens set revoked_at = now() - interval '20 hours' "
                + "where user_id = ? and rotated_to = ?", PLAYER, lost.sessionId());
        assertThatThrownBy(() -> refreshTokenService.rotate(first))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThatThrownBy(() -> refreshTokenService.rotate(first))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(activeTokens()).isEqualTo(1);
        assertThat(refreshTokenService.rotate(otherDevice).userId()).isEqualTo(PLAYER);
    }

    @Test
    void anHonestRotationStillLeavesTheSuccessorUsable() {
        String first = refreshTokenService.issue(PLAYER).raw();

        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(first);
        RefreshTokenService.Rotation second = refreshTokenService.rotate(rotation.refreshToken());

        assertThat(second.userId()).isEqualTo(PLAYER);
        assertThat(activeTokens()).isEqualTo(1);
    }
}
