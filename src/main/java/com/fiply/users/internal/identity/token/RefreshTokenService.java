package com.fiply.users.internal.identity.token;

import com.fiply.users.internal.domain.RefreshToken;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.Tokens;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final AuthProperties properties;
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
        RefreshToken current = repository.findByTokenHash(Tokens.sha256Hex(rawToken))
                .orElseThrow(() -> new InvalidCredentialsException("Invalid refresh token"));

        if (current.isRevoked()) {
            if (!withdrawUnusedSuccessor(current, now)) {
                revokeAllActive(current.getUserId(), now);
                throw new InvalidCredentialsException("Refresh token reuse detected");
            }
        } else if (!current.isActive(now)) {
            throw new InvalidCredentialsException("Refresh token expired");
        }

        String newRaw = Tokens.random();
        RefreshToken successor = RefreshToken.issue(current.getUserId(), Tokens.sha256Hex(newRaw), now, now.plus(properties.refreshTtl()));
        repository.save(successor);
        current.rotateTo(successor.getId(), now);
        return new Rotation(current.getUserId(), newRaw, successor.getId());
    }

    @Transactional
    void revoke(String rawToken) {
        repository.findByTokenHash(Tokens.sha256Hex(rawToken))
                .ifPresent(token -> token.revoke(OffsetDateTime.now(clock)));
    }

    private boolean withdrawUnusedSuccessor(RefreshToken current, OffsetDateTime now) {
        if (current.getRotatedTo() == null
                || !current.getRevokedAt().isAfter(now.minus(properties.refreshReuseGrace()))) {
            return false;
        }
        return repository.findLockedById(current.getRotatedTo())
                .filter(successor -> successor.isActive(now))
                .map(successor -> {
                    successor.revoke(now);
                    return true;
                })
                .orElse(false);
    }

    private void revokeAllActive(UUID userId, OffsetDateTime now) {
        repository.findByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now));
    }

    record Issued(UUID id, String raw) {
    }

    record Rotation(UUID userId, String refreshToken, UUID sessionId) {
    }
}
