package com.fiply.users.internal.identity.token;

import com.fiply.users.internal.AccountSuspendedException;
import com.fiply.users.internal.domain.RefreshToken;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.Tokens;
import com.fiply.users.internal.identity.exception.AccountDeletedException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final AuthProperties properties;
    private final SuccessorCache successorCache;
    private final Clock clock;

    @Transactional
    Issued issue(UUID userId) {
        String raw = Tokens.random();
        OffsetDateTime now = OffsetDateTime.now(clock);
        RefreshToken token = RefreshToken.issue(userId, Tokens.sha256Hex(raw), now, now.plus(properties.refreshTtl()));
        repository.save(token);
        return new Issued(token.getId(), raw);
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    Rotation rotate(String rawToken) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        String tokenHash = Tokens.sha256Hex(rawToken);
        List<String> ownerStatus = repository.lockOwnerOfToken(tokenHash);
        RefreshToken current = repository.findByTokenHash(tokenHash)
                .orElseThrow(() -> {
                    log.info("Refresh refused: unknown token");
                    return new InvalidCredentialsException("Invalid refresh token");
                });
        refuseUnusableOwner(current, ownerStatus);

        if (current.isRevoked()) {
            Optional<RefreshToken> successor = current.getRotatedTo() == null
                    ? Optional.empty()
                    : repository.findLockedById(current.getRotatedTo());
            if (successor.filter(next -> next.isActive(now)).isPresent()) {
                RefreshToken next = successor.get();
                if (withinGrace(current, now)) {
                    Optional<String> same = successorCache.recall(current.getId(), rawToken)
                            .filter(raw -> Tokens.sha256Hex(raw).equals(next.getTokenHash()));
                    if (same.isPresent()) {
                        log.info("Refresh replay within the grace window answered with the same successor: user={} "
                                + "token={} successor={}", current.getUserId(), current.getId(), next.getId());
                        return new Rotation(current.getUserId(), same.get(), next.getId());
                    }
                }
                next.revoke(now, RefreshToken.RevokeReason.WITHDRAWN);
                if (!withinGrace(current, now)) {
                    log.info("Refresh refused: late replay of a token whose successor was never used, only that "
                                    + "session ended: user={} token={} rotatedAt={} sessionEnded={}",
                            current.getUserId(), current.getId(), current.getRevokedAt(), current.getRotatedTo());
                    throw new InvalidCredentialsException("Refresh token already rotated");
                }
                log.info("Refresh replay forgiven within the grace window: user={} token={} rotatedAt={}",
                        current.getUserId(), current.getId(), current.getRevokedAt());
            } else if (sessionAlreadyEnded(current, successor)) {
                log.info("Refresh refused: the session had already ended, no other session touched: user={} "
                                + "token={} revokedAt={} reason={} rotatedTo={}",
                        current.getUserId(), current.getId(), current.getRevokedAt(), current.getRevokeReason(),
                        current.getRotatedTo());
                throw new InvalidCredentialsException("Refresh token revoked");
            } else {
                int revoked = revokeAllActive(current.getUserId(), now);
                log.warn("Refresh refused: reuse of a spent token, every session revoked: user={} token={} "
                                + "spentAt={} reason={} rotatedTo={} sessionsRevoked={}",
                        current.getUserId(), current.getId(), current.getRevokedAt(), current.getRevokeReason(),
                        current.getRotatedTo(), revoked);
                throw new InvalidCredentialsException("Refresh token reuse detected");
            }
        } else if (!current.isActive(now)) {
            log.info("Refresh refused: expired token: user={} token={}", current.getUserId(), current.getId());
            throw new InvalidCredentialsException("Refresh token expired");
        }

        String newRaw = Tokens.random();
        RefreshToken successor = RefreshToken.issue(current.getUserId(), Tokens.sha256Hex(newRaw), now, now.plus(properties.refreshTtl()));
        repository.save(successor);
        current.rotateTo(successor.getId(), now);
        successorCache.remember(current.getId(), rawToken, newRaw, properties.refreshReuseGrace());
        return new Rotation(current.getUserId(), newRaw, successor.getId());
    }

    @Transactional
    void revoke(String rawToken) {
        repository.findByTokenHash(Tokens.sha256Hex(rawToken))
                .ifPresent(token -> {
                    log.info("Signed out: user={} token={} alreadyRevoked={}", token.getUserId(), token.getId(),
                            token.isRevoked());
                    token.revoke(OffsetDateTime.now(clock), RefreshToken.RevokeReason.SIGNED_OUT);
                });
    }

    private static void refuseUnusableOwner(RefreshToken current, List<String> ownerStatus) {
        if (ownerStatus.contains(UserStatus.DELETED.name())) {
            log.info("Refresh refused: the account is deleted: user={} token={}", current.getUserId(), current.getId());
            throw new AccountDeletedException();
        }
        if (ownerStatus.contains(UserStatus.SUSPENDED.name())) {
            log.info("Refresh refused: the account is suspended: user={} token={}", current.getUserId(),
                    current.getId());
            throw new AccountSuspendedException(current.getUserId());
        }
    }

    private boolean withinGrace(RefreshToken current, OffsetDateTime now) {
        return current.getRevokedAt().isAfter(now.minus(properties.refreshReuseGrace()));
    }

    private static boolean sessionAlreadyEnded(RefreshToken current, Optional<RefreshToken> successor) {
        if (current.getRotatedTo() == null) {
            return !current.wasWithdrawn();
        }
        return successor.filter(next -> next.getRotatedTo() == null).isPresent();
    }

    private int revokeAllActive(UUID userId, OffsetDateTime now) {
        List<RefreshToken> active = repository.findByUserIdAndRevokedAtIsNull(userId);
        active.forEach(token -> token.revoke(now, RefreshToken.RevokeReason.ENDED));
        return active.size();
    }

    record Issued(UUID id, String raw) {
    }

    record Rotation(UUID userId, String refreshToken, UUID sessionId) {
    }
}
