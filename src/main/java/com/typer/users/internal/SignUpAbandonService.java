package com.typer.users.internal;

import com.typer.shared.PlayerActivity;
import com.typer.shared.events.UserDeletedEvent;
import com.typer.users.internal.domain.EmailLoginCodeRepository;
import com.typer.users.internal.domain.RefreshTokenRepository;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserIdentityRepository;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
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
        refreshTokenRepository.deleteAllOfUser(userId);
        identityRepository.deleteAllOfUser(userId);
        codeRepository.deleteAllOfUser(userId, user.getEmail());
        userRepository.delete(user);
        eventPublisher.publishEvent(new UserDeletedEvent(userId, clock.instant()));
    }
}
