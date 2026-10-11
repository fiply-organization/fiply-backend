package com.fiply.users.internal;

import com.fiply.shared.PlayerActivity;
import com.fiply.shared.events.UserDeletedEvent;
import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SignUpAbandonService {

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailLoginCodeRepository codeRepository;
    private final List<PlayerActivity> activities;
    private final CurrentUserPort currentUserPort;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final AccountProperties accountProperties;
    private final TransactionOperations transactions;

    @Transactional
    public void abandon() {
        UUID userId = currentUserPort.currentUserId();
        Optional<User> found = userRepository.findById(userId);
        if (found.isEmpty() || found.get().isDeleted()) {
            return;
        }
        User user = found.get();
        if (!user.isLoginGenerated()) {
            throw new SignUpNotAbandonableException(SignUpNotAbandonableException.Reason.NICKNAME_CHOSEN,
                    "The player already chose a nickname, so the sign-up is finished");
        }
        if (activities.stream().anyMatch(activity -> activity.hasActivity(userId))) {
            throw new SignUpNotAbandonableException(SignUpNotAbandonableException.Reason.ACCOUNT_IN_USE,
                    "The account already has predictions or group memberships");
        }
        remove(user);
    }

    public int removeAbandoned() {
        OffsetDateTime before = OffsetDateTime.now(clock).minus(accountProperties.abandonedSignUpTtl());
        int removed = 0;
        for (UUID userId : userRepository.findUnfinishedSignUpsCreatedBefore(before)) {
            Boolean gone = transactions.execute(status -> removeIfStillAbandoned(userId, before));
            if (Boolean.TRUE.equals(gone)) {
                removed++;
            }
        }
        return removed;
    }

    private boolean removeIfStillAbandoned(UUID userId, OffsetDateTime before) {
        Optional<User> found = userRepository.findById(userId);
        if (found.isEmpty()) {
            return false;
        }
        User user = found.get();
        boolean abandoned = user.getStatus() == UserStatus.ACTIVE
                && user.isLoginGenerated()
                && user.getCreatedAt().isBefore(before)
                && activities.stream().noneMatch(activity -> activity.hasActivity(userId));
        if (abandoned) {
            remove(user);
        }
        return abandoned;
    }

    private void remove(User user) {
        UUID userId = user.getId();
        refreshTokenRepository.deleteAllOfUser(userId);
        identityRepository.deleteAllOfUser(userId);
        codeRepository.deleteAllOfUser(userId, user.getEmail());
        userRepository.delete(user);
        eventPublisher.publishEvent(new UserDeletedEvent(userId, clock.instant()));
    }
}
