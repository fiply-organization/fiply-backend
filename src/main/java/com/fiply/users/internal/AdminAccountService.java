package com.fiply.users.internal;

import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import com.fiply.shared.events.AdminActionEvent;
import com.fiply.users.internal.domain.RefreshToken;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserIdentity;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.EmailCodeService;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.SuspendedAccounts;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    private static final String ACCOUNT = "USER";

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccountDeletion accountDeletion;
    private final SuspendedAccounts suspendedAccounts;
    private final CurrentUserPort currentUserPort;
    private final EmailCodeService emailCodeService;
    private final MailQueue mailQueue;
    private final MessageSource messages;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public void suspend(UUID userId, String reason, OffsetDateTime until) {
        User user = actionableAccount(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (until != null && !until.isAfter(now)) {
            throw new InvalidAccountUpdateException("until must lie in the future");
        }
        user.suspend(reason == null || reason.isBlank() ? null : reason.trim(), now, until);
        revokeSessions(userId, now);
        AfterCommit.updateAccountMarker(() -> {
            if (until == null) {
                suspendedAccounts.mark(userId);
            } else {
                suspendedAccounts.mark(userId, Duration.between(OffsetDateTime.now(clock), until));
            }
        });
        audit("SUSPEND", userId, until == null ? "until reinstated" : "until " + until, now);
        log.info("Admin {} suspended account {}", currentUserPort.currentUserId(), userId);
    }

    @Transactional
    public void reinstate(UUID userId) {
        User user = actionableAccount(userId);
        user.reinstate();
        AfterCommit.updateAccountMarker(() -> suspendedAccounts.clear(userId));
        audit("REINSTATE", userId, null, OffsetDateTime.now(clock));
        log.info("Admin {} reinstated account {}", currentUserPort.currentUserId(), userId);
    }

    @Transactional
    public int reinstateEndedSuspensions() {
        List<User> ended = userRepository.findSuspensionsEndedBy(OffsetDateTime.now(clock));
        ended.forEach(user -> {
            user.reinstate();
            UUID userId = user.getId();
            AfterCommit.updateAccountMarker(() -> suspendedAccounts.clear(userId));
        });
        return ended.size();
    }

    @Transactional
    public void signOut(UUID userId) {
        actionableAccount(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        revokeSessions(userId, now);
        audit("SIGN_OUT", userId, null, now);
        log.info("Admin {} signed account {} out everywhere", currentUserPort.currentUserId(), userId);
    }

    @Transactional
    public void rename(UUID userId, String login) {
        User user = actionableAccount(userId);
        if (user.getLogin().equals(login)) {
            return;
        }
        if (!user.getLogin().equalsIgnoreCase(login) && userRepository.existsByLogin(login)) {
            throw new IdentityConflictException("Nickname is already taken");
        }
        user.renameByAdmin(login);
        try {
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new IdentityConflictException("Nickname is already taken");
        }
        audit("RENAME", userId, null, OffsetDateTime.now(clock));
        log.info("Admin {} renamed account {}", currentUserPort.currentUserId(), userId);
    }

    @Transactional(noRollbackFor = AdminActionRefusedException.class)
    public void changeEmail(UUID userId, String email, String code) {
        User user = actionableAccount(userId);
        List<UserIdentity> emailIdentities = identityRepository.findByUserIdAndProvider(userId, Provider.EMAIL);
        if (emailIdentities.isEmpty()) {
            throw new EmailChangeRefusedException(EmailChangeRefusedException.Reason.PROVIDER_OWNS_EMAIL,
                    "This account signs in through its provider, which owns the address");
        }
        if (user.getEmail().equals(email)) {
            return;
        }
        if (userRepository.existsByEmail(email)) {
            throw new IdentityConflictException("Another account already uses this address");
        }
        UUID adminId = currentUserPort.currentUserId();
        User admin = userRepository.findById(adminId).orElseThrow(() -> new PlayerNotFoundException(adminId));
        try {
            emailCodeService.confirmAdminRole(admin.getEmail(), code, admin.getId());
        } catch (InvalidCredentialsException e) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.INVALID_CODE,
                    "The confirmation code is wrong or has expired");
        }
        String previous = user.getEmail();
        user.changeEmail(email);
        identityRepository.deleteAll(emailIdentities);
        identityRepository.flush();
        identityRepository.save(UserIdentity.link(userId, Provider.EMAIL, email, email));
        OffsetDateTime now = OffsetDateTime.now(clock);
        revokeSessions(userId, now);
        Locale locale = user.getLanguage().locale();
        List<BrandedMail> notices = List.of(notice(previous, locale), notice(email, locale));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                notices.forEach(mailQueue::enqueue);
            }
        });
        audit("CHANGE_EMAIL", userId, null, now);
        log.info("Admin {} changed the sign-in address of account {}", adminId, userId);
    }

    @Transactional
    public void delete(UUID userId) {
        User user = actionableAccount(userId);
        accountDeletion.deleteHandingGroupsOn(user);
        audit("DELETE", userId, null, OffsetDateTime.now(clock));
        log.info("Admin {} deleted account {}", currentUserPort.currentUserId(), userId);
    }

    private BrandedMail notice(String to, Locale locale) {
        return BrandedMail.notice(to, locale,
                messages.getMessage("mail.adminEmailChange.subject", null, locale),
                messages.getMessage("mail.adminEmailChange.heading", null, locale),
                messages.getMessage("mail.adminEmailChange.intro", null, locale),
                List.of(messages.getMessage("mail.roleChange.note", null, locale)));
    }

    private void revokeSessions(UUID userId, OffsetDateTime now) {
        refreshTokenRepository.lockOwner(userId);
        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now, RefreshToken.RevokeReason.ENDED));
    }

    private void audit(String action, UUID userId, String detail, OffsetDateTime at) {
        eventPublisher.publishEvent(AdminActionEvent.of(currentUserPort.currentUserId(), action, ACCOUNT, userId,
                detail, at));
    }

    private User actionableAccount(UUID userId) {
        if (userId.equals(currentUserPort.currentUserId())) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.OWN_ACCOUNT,
                    "An admin cannot act on their own account here");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new PlayerNotFoundException(userId));
        if (user.isDeleted()) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.ACCOUNT_DELETED,
                    "Account " + userId + " is already deleted");
        }
        if (user.getRole() == UserGlobalRole.ADMIN) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.ADMIN_ACCOUNT,
                    "Another admin's account is changed in the database, not here");
        }
        return user;
    }
}
