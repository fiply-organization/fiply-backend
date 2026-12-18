package com.fiply.users.internal;

import com.fiply.users.Avatar;
import com.fiply.users.internal.domain.RefreshToken;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentity;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.EmailChangeTicket;
import com.fiply.users.internal.identity.EmailCodeService;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountUpdateService {

    private static final int MAX_ROTATIONS_DURING_CHANGE = 64;

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailCodeService emailCodeService;
    private final EmailChangeTicket emailChangeTicket;
    private final CurrentUserPort currentUserPort;
    private final Clock clock;
    private final AccountProperties accountProperties;
    private final AccountDeletion accountDeletion;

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
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime changeableFrom = user.loginChangeableFrom(accountProperties.loginChangeInterval(), now);
        if (changeableFrom != null) {
            throw new LoginChangeTooSoonException(changeableFrom);
        }
        if (!user.getLogin().equalsIgnoreCase(login) && userRepository.existsByLogin(login)) {
            throw new IdentityConflictException("Nickname is already taken");
        }
        user.changeLogin(login, now, accountProperties.onboardingWindow());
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
    public AccountView changeAvatar(Avatar avatar) {
        User user = currentUser();
        user.changeAvatar(avatar);
        return view(user);
    }

    public void startCurrentEmailCheck() {
        UUID userId = currentUserPort.currentUserId();
        requireOwnEmailIdentity(userId);
        emailCodeService.startCurrentEmailCheck(load(userId).getEmail(), userId);
    }

    public void confirmCurrentEmail(String code) {
        UUID userId = currentUserPort.currentUserId();
        requireOwnEmailIdentity(userId);
        UUID sessionId = currentSession();
        emailCodeService.confirmCurrentEmail(load(userId).getEmail(), code, userId);
        emailChangeTicket.grant(userId, sessionId);
    }

    public void startEmailChange(String email) {
        UUID userId = currentUserPort.currentUserId();
        requireOwnEmailIdentity(userId);
        requireConfirmedCurrentEmail(userId);
        User user = load(userId);
        if (user.getEmail().equals(email)) {
            throw new IdentityConflictException("This is already the address on the account");
        }
        emailCodeService.startEmailChange(email, userId);
    }

    @Transactional
    public AccountView confirmEmailChange(String email, String code) {
        UUID userId = currentUserPort.currentUserId();
        requireOwnEmailIdentity(userId);
        requireConfirmedCurrentEmail(userId);
        emailCodeService.confirmEmailChange(email, code, userId);
        if (userRepository.existsByEmail(email)) {
            throw new IdentityConflictException("Sign in with the method you used to create this account");
        }
        User user = load(userId);
        user.changeEmail(email);
        repointEmailIdentity(userId, email);
        emailChangeTicket.revoke(userId);
        signOutOtherDevices(userId, currentUserPort.currentSessionId().orElse(null));
        return view(user);
    }

    private void signOutOtherDevices(UUID userId, UUID keep) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        refreshTokenRepository.lockOwner(userId);
        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId).stream()
                .filter(token -> !token.getId().equals(keep))
                .forEach(token -> token.revoke(now, RefreshToken.RevokeReason.ENDED));
    }

    private void requireOwnEmailIdentity(UUID userId) {
        if (identityRepository.findByUserIdAndProvider(userId, Provider.EMAIL).isEmpty()) {
            throw new EmailChangeRefusedException(EmailChangeRefusedException.Reason.PROVIDER_OWNS_EMAIL,
                    "This account signs in through its provider, which owns the address");
        }
    }

    private boolean sameSession(UUID userId, UUID confirmedBy, UUID current) {
        UUID link = confirmedBy;
        for (int hop = 0; hop < MAX_ROTATIONS_DURING_CHANGE && link != null; hop++) {
            if (link.equals(current)) {
                return true;
            }
            link = refreshTokenRepository.findById(link)
                    .filter(token -> token.getUserId().equals(userId))
                    .map(RefreshToken::getRotatedTo)
                    .orElse(null);
        }
        return false;
    }

    private UUID currentSession() {
        return currentUserPort.currentSessionId().orElseThrow(() -> new EmailChangeRefusedException(
                EmailChangeRefusedException.Reason.CURRENT_EMAIL_NOT_CONFIRMED,
                "This sign-in carries no session, so it cannot hold the confirmation"));
    }

    private void requireConfirmedCurrentEmail(UUID userId) {
        Optional<UUID> session = currentUserPort.currentSessionId();
        boolean granted = session.isPresent() && emailChangeTicket.grantedSession(userId)
                .map(confirmedBy -> sameSession(userId, confirmedBy, session.get()))
                .orElse(false);
        if (!granted) {
            throw new EmailChangeRefusedException(EmailChangeRefusedException.Reason.CURRENT_EMAIL_NOT_CONFIRMED,
                    "Confirm the address currently on the account first");
        }
    }

    @Transactional
    public void deleteAccount() {
        UUID userId = currentUserPort.currentUserId();
        User user = load(userId);
        if (user.isDeleted()) {
            return;
        }
        accountDeletion.delete(user);
        log.info("Account {} deleted at the player's request", userId);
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

    AccountView view(User user) {
        List<String> loginMethods = identityRepository.findByUserId(user.getId()).stream()
                .map(identity -> identity.getProvider().name())
                .distinct()
                .sorted()
                .toList();
        return new AccountView(user.getId(), user.getLogin(), user.isLoginGenerated(),
                user.loginChangeableFrom(accountProperties.loginChangeInterval(), OffsetDateTime.now(clock)),
                user.getEmail(),
                loginMethods,
                loginMethods.contains(Provider.EMAIL.name()),
                user.getAvatar(),
                user.getLanguage().name(),
                user.getCreatedAt());
    }
}
