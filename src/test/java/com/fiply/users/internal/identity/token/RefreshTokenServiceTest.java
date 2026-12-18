package com.fiply.users.internal.identity.token;

import com.fiply.users.internal.AccountSuspendedException;
import com.fiply.users.internal.domain.RefreshToken;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.Tokens;
import com.fiply.users.internal.identity.exception.AccountDeletedException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-18T10:00:00Z");
    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    RefreshTokenRepository repository;

    @Mock
    SuccessorCache successorCache;

    private final AuthProperties properties = new AuthProperties("iss", Duration.ofMinutes(15),
            Duration.ofDays(30), Duration.ofSeconds(30), Duration.ofMinutes(10), Duration.ofMinutes(30), "from", null,
            new AuthProperties.CodeSends(5, Duration.ofHours(1), Duration.ofSeconds(60)), new AuthProperties.Cookie(true, "Strict"));
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private RefreshTokenService service() {
        return new RefreshTokenService(repository, properties, successorCache, clock);
    }

    @Test
    void issue_persistsHashedTokenAndReturnsRaw() {
        when(repository.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));

        String raw = service().issue(USER_ID).raw();

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        RefreshToken saved = captor.getValue();
        assertThat(raw).isNotBlank();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getTokenHash()).isEqualTo(Tokens.sha256Hex(raw));
        assertThat(saved.getExpiresAt()).isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(30));
    }

    @Test
    void rotate_revokesCurrentAndIssuesSuccessor() {
        String raw = "current-raw";
        RefreshToken current = active(raw);
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(current));
        when(repository.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));

        RefreshTokenService.Rotation rotation = service().rotate(raw);

        assertThat(rotation.userId()).isEqualTo(USER_ID);
        assertThat(rotation.refreshToken()).isNotBlank().isNotEqualTo(raw);
        assertThat(current.isRevoked()).isTrue();
    }

    @Test
    void rotate_onReuseOfAWithdrawnToken_revokesWholeFamily() {
        String raw = "reused";
        RefreshToken revoked = active(raw);
        revoked.revoke(now().minusHours(1), RefreshToken.RevokeReason.WITHDRAWN);
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(revoked));
        RefreshToken sibling = active("sibling");
        when(repository.findByUserIdAndRevokedAtIsNull(USER_ID)).thenReturn(List.of(sibling));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(InvalidCredentialsException.class);

        assertThat(sibling.isRevoked()).isTrue();
    }

    @Test
    void rotate_retriedWithinGraceBeforeSuccessorIsUsed_replacesSuccessorInsteadOfRevokingFamily() {
        String raw = "retried";
        RefreshToken previous = active(raw);
        RefreshToken unusedSuccessor = active("unused-successor");
        previous.rotateTo(unusedSuccessor.getId(), now().minusSeconds(10));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(previous));
        when(repository.findLockedById(unusedSuccessor.getId())).thenReturn(Optional.of(unusedSuccessor));
        when(repository.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));

        RefreshTokenService.Rotation rotation = service().rotate(raw);

        assertThat(rotation.userId()).isEqualTo(USER_ID);
        assertThat(rotation.sessionId()).isNotEqualTo(unusedSuccessor.getId());
        assertThat(unusedSuccessor.isRevoked()).isTrue();
        assertThat(previous.getRotatedTo()).isEqualTo(rotation.sessionId());
        verify(repository, never()).findByUserIdAndRevokedAtIsNull(any());
    }

    @Test
    void rotate_retriedWithinGraceWithTheSuccessorStillCached_answersWithTheSameSuccessor() {
        String raw = "burst";
        RefreshToken previous = active(raw);
        RefreshToken unusedSuccessor = active("cached-successor");
        previous.rotateTo(unusedSuccessor.getId(), now().minusSeconds(1));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(previous));
        when(repository.findLockedById(unusedSuccessor.getId())).thenReturn(Optional.of(unusedSuccessor));
        when(successorCache.recall(previous.getId(), raw)).thenReturn(Optional.of("cached-successor"));

        RefreshTokenService.Rotation rotation = service().rotate(raw);

        assertThat(rotation.refreshToken()).isEqualTo("cached-successor");
        assertThat(rotation.sessionId()).isEqualTo(unusedSuccessor.getId());
        assertThat(unusedSuccessor.isActive(now())).isTrue();
        verify(repository, never()).save(any());
    }

    @Test
    void rotate_retriedWithinGraceWithACachedTokenThatIsNotTheSuccessor_replacesTheSuccessor() {
        String raw = "stale-cache";
        RefreshToken previous = active(raw);
        RefreshToken unusedSuccessor = active("real-successor");
        previous.rotateTo(unusedSuccessor.getId(), now().minusSeconds(1));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(previous));
        when(repository.findLockedById(unusedSuccessor.getId())).thenReturn(Optional.of(unusedSuccessor));
        when(successorCache.recall(previous.getId(), raw)).thenReturn(Optional.of("something-else"));
        when(repository.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));

        RefreshTokenService.Rotation rotation = service().rotate(raw);

        assertThat(rotation.sessionId()).isNotEqualTo(unusedSuccessor.getId());
        assertThat(unusedSuccessor.isRevoked()).isTrue();
    }

    @Test
    void rotate_retriedWithinGraceAfterSuccessorWasUsed_revokesWholeFamily() {
        String raw = "replayed";
        RefreshToken previous = active(raw);
        RefreshToken usedSuccessor = active("used-successor");
        previous.rotateTo(usedSuccessor.getId(), now().minusSeconds(10));
        usedSuccessor.rotateTo(UUID.randomUUID(), now().minusSeconds(5));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(previous));
        when(repository.findLockedById(usedSuccessor.getId())).thenReturn(Optional.of(usedSuccessor));
        RefreshToken sibling = active("sibling");
        when(repository.findByUserIdAndRevokedAtIsNull(USER_ID)).thenReturn(List.of(sibling));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(InvalidCredentialsException.class);

        assertThat(sibling.isRevoked()).isTrue();
    }

    @Test
    void rotate_retriedAfterGraceBeforeSuccessorIsUsed_endsOnlyThatSession() {
        String raw = "late";
        RefreshToken previous = active(raw);
        RefreshToken unusedSuccessor = active("unused-successor");
        previous.rotateTo(unusedSuccessor.getId(), now().minusHours(20));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(previous));
        when(repository.findLockedById(unusedSuccessor.getId())).thenReturn(Optional.of(unusedSuccessor));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(InvalidCredentialsException.class);

        assertThat(unusedSuccessor.isRevoked()).isTrue();
        verify(repository, never()).findByUserIdAndRevokedAtIsNull(any());
        verify(repository, never()).save(any());
    }

    @Test
    void rotate_retriedAfterGraceOnceSuccessorWasUsed_revokesWholeFamily() {
        String raw = "late-replayed";
        RefreshToken previous = active(raw);
        RefreshToken usedSuccessor = active("used-successor");
        previous.rotateTo(usedSuccessor.getId(), now().minusHours(20));
        usedSuccessor.rotateTo(UUID.randomUUID(), now().minusHours(19));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(previous));
        when(repository.findLockedById(usedSuccessor.getId())).thenReturn(Optional.of(usedSuccessor));
        RefreshToken sibling = active("sibling");
        when(repository.findByUserIdAndRevokedAtIsNull(USER_ID)).thenReturn(List.of(sibling));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(InvalidCredentialsException.class);

        assertThat(sibling.isRevoked()).isTrue();
    }

    @Test
    void rotate_ofATokenOfADeletedAccount_saysSoInsteadOfReportingReuse() {
        String raw = "revoked-by-deletion";
        RefreshToken revoked = active(raw);
        revoked.revoke(now().minusMinutes(5), RefreshToken.RevokeReason.ENDED);
        when(repository.lockOwnerOfToken(Tokens.sha256Hex(raw))).thenReturn(List.of("DELETED"));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(AccountDeletedException.class);

        verify(repository, never()).findByUserIdAndRevokedAtIsNull(any());
        verify(repository, never()).save(any());
    }

    @Test
    void rotate_ofATokenOfASuspendedAccount_saysSoInsteadOfReportingReuse() {
        String raw = "revoked-by-suspension";
        RefreshToken revoked = active(raw);
        revoked.revoke(now().minusMinutes(5), RefreshToken.RevokeReason.ENDED);
        when(repository.lockOwnerOfToken(Tokens.sha256Hex(raw))).thenReturn(List.of("SUSPENDED"));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(AccountSuspendedException.class);

        verify(repository, never()).findByUserIdAndRevokedAtIsNull(any());
        verify(repository, never()).save(any());
    }

    @Test
    void rotate_ofATokenWhoseSessionWasEnded_refusesOnlyThatToken() {
        for (RefreshToken.RevokeReason reason : List.of(RefreshToken.RevokeReason.SIGNED_OUT,
                RefreshToken.RevokeReason.ENDED)) {
            String raw = "ended-" + reason;
            RefreshToken ended = active(raw);
            ended.revoke(now().minusHours(3), reason);
            when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(ended));

            assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(InvalidCredentialsException.class);
        }

        verify(repository, never()).findByUserIdAndRevokedAtIsNull(any());
        verify(repository, never()).save(any());
    }

    @Test
    void rotate_ofARotatedTokenWhoseUnusedSuccessorWasEnded_refusesOnlyThatToken() {
        String raw = "rotated-then-ended";
        RefreshToken previous = active(raw);
        RefreshToken endedSuccessor = active("ended-successor");
        previous.rotateTo(endedSuccessor.getId(), now().minusHours(5));
        endedSuccessor.revoke(now().minusHours(1), RefreshToken.RevokeReason.ENDED);
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(previous));
        when(repository.findLockedById(endedSuccessor.getId())).thenReturn(Optional.of(endedSuccessor));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(InvalidCredentialsException.class);

        verify(repository, never()).findByUserIdAndRevokedAtIsNull(any());
        verify(repository, never()).save(any());
    }

    @Test
    void rotate_onExpiredToken_throws() {
        String raw = "expired";
        RefreshToken expired = RefreshToken.issue(USER_ID, Tokens.sha256Hex(raw),
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusDays(40),
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusDays(10));
        when(repository.findByTokenHash(Tokens.sha256Hex(raw))).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service().rotate(raw)).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void rotate_onUnknownToken_throws() {
        when(repository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().rotate("nope")).isInstanceOf(InvalidCredentialsException.class);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
    }

    private RefreshToken active(String raw) {
        OffsetDateTime issuedAt = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
        return RefreshToken.issue(USER_ID, Tokens.sha256Hex(raw), issuedAt, issuedAt.plusDays(30));
    }
}
