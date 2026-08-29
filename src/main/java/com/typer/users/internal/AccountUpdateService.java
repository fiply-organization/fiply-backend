package com.typer.users.internal;

import com.typer.shared.events.UserDeletedEvent;
import com.typer.users.internal.domain.RefreshTokenRepository;
import com.typer.users.internal.domain.Language;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserIdentity;
import com.typer.users.internal.domain.UserIdentityRepository;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.identity.EmailCodeService;
import com.typer.users.internal.identity.Provider;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountUpdateService {

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailCodeService emailCodeService;
    private final CurrentUserPort currentUserPort;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AccountView currentAccount() {
        return view(currentUser());
    }

    @Transactional
    public AccountView changeLogin(String login) {
        User user = currentUser();
        if (user.getLogin().equals(login)) {
            return view(user);
        }
        if (userRepository.existsByLogin(login)) {
            throw new IdentityConflictException("Nickname is already taken");
        }
        user.changeLogin(login);
        try {
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new IdentityConflictException("Nickname is already taken");
        }
        return view(user);
    }

    @Transactional
    public AccountView changeLanguage(String tag) {
        Language language = Language.parse(tag)
                .orElseThrow(() -> new InvalidAccountUpdateException("Unsupported language: " + tag));
        User user = currentUser();
        user.changeLanguage(language);
        return view(user);
    }

    @Transactional
    public AccountView changeAvatar(String avatarId) {
        String url = AvatarCatalog.urlOf(avatarId)
                .orElseThrow(() -> new InvalidAccountUpdateException("Unknown avatar: " + avatarId));
        User user = currentUser();
        user.changeAvatar(url);
        return view(user);
    }

    public void startEmailChange(String email) {
        UUID userId = currentUserPort.currentUserId();
        User user = load(userId);
        if (user.getEmail().equals(email)) {
            throw new IdentityConflictException("This is already the address on the account");
        }
        if (userRepository.existsByEmail(email)) {
            return;
        }
        emailCodeService.startEmailChange(email, userId);
    }

    @Transactional
    public AccountView confirmEmailChange(String email, String code) {
        UUID userId = currentUserPort.currentUserId();
        emailCodeService.confirmEmailChange(email, code, userId);
        if (userRepository.existsByEmail(email)) {
            throw new IdentityConflictException("Sign in with the method you used to create this account");
        }
        User user = load(userId);
        user.changeEmail(email);
        repointEmailIdentity(userId, email);
        return view(user);
    }

    @Transactional
    public void deleteAccount() {
        UUID userId = currentUserPort.currentUserId();
        User user = load(userId);
        if (user.isDeleted()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        identityRepository.deleteAll(identityRepository.findByUserId(userId));
        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now));
        user.anonymize();
        eventPublisher.publishEvent(new UserDeletedEvent(userId, now.toInstant()));
    }

    private void repointEmailIdentity(UUID userId, String email) {
        List<UserIdentity> emailIdentities = identityRepository.findByUserIdAndProvider(userId, Provider.EMAIL);
        if (emailIdentities.isEmpty()) {
            return;
        }
        identityRepository.deleteAll(emailIdentities);
        identityRepository.flush();
        identityRepository.save(UserIdentity.link(userId, Provider.EMAIL, email, email));
    }

    private User currentUser() {
        return load(currentUserPort.currentUserId());
    }

    private User load(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Authenticated token points at a missing user"));
    }

    private static AccountView view(User user) {
        return new AccountView(user.getId(), user.getLogin(), user.getEmail(), user.getAvatarUrl(),
                user.getLanguage().name(),
                user.getCreatedAt());
    }
}
