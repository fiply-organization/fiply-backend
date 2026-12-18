package com.fiply.users.internal;

import com.fiply.shared.LedGroups;
import com.fiply.shared.events.UserDeletedEvent;
import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import com.fiply.users.internal.domain.RefreshToken;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.SuspendedAccounts;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class AccountDeletion {

    private final UserIdentityRepository identityRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailLoginCodeRepository codeRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final List<LedGroups> ledGroups;
    private final SuspendedAccounts suspendedAccounts;
    private final AuthProperties authProperties;

    private void requireNoGroupsToHandOver(UUID userId) {
        List<LedGroups.LedGroup> toHandOver = ledGroups.stream()
                .flatMap(source -> source.ledWithOthers(userId).stream())
                .toList();
        if (!toHandOver.isEmpty()) {
            throw new AccountDeletionRefusedException(toHandOver);
        }
    }

    void delete(User user) {
        requireNoGroupsToHandOver(user.getId());
        erase(user);
    }

    void deleteHandingGroupsOn(User user) {
        erase(user);
    }

    private void erase(User user) {
        UUID userId = user.getId();
        OffsetDateTime now = OffsetDateTime.now(clock);
        identityRepository.deleteAll(identityRepository.findByUserId(userId));
        refreshTokenRepository.lockOwner(userId);
        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now, RefreshToken.RevokeReason.ENDED));
        codeRepository.deleteAllOfUser(userId, user.getEmail());
        user.anonymize();
        eventPublisher.publishEvent(new UserDeletedEvent(userId, now.toInstant()));
        AfterCommit.updateAccountMarker(() -> suspendedAccounts.markDeleted(userId, authProperties.accessTtl()));
    }
}
