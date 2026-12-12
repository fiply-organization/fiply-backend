package com.fiply.users.internal;

import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.identity.SuspendedAccounts;
import com.fiply.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccountDeletion accountDeletion;
    private final SuspendedAccounts suspendedAccounts;
    private final CurrentUserPort currentUserPort;
    private final Clock clock;

    @Transactional
    public void suspend(UUID userId, String reason) {
        User user = actionableAccount(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        user.suspend(reason == null || reason.isBlank() ? null : reason.trim(), now);
        refreshTokenRepository.lockOwner(userId);
        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now));
        AfterCommit.updateAccountMarker(() -> suspendedAccounts.mark(userId));
        log.info("Admin {} suspended account {}", currentUserPort.currentUserId(), userId);
    }

    @Transactional
    public void reinstate(UUID userId) {
        User user = actionableAccount(userId);
        user.reinstate();
        AfterCommit.updateAccountMarker(() -> suspendedAccounts.clear(userId));
        log.info("Admin {} reinstated account {}", currentUserPort.currentUserId(), userId);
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
        log.info("Admin {} renamed account {}", currentUserPort.currentUserId(), userId);
    }

    @Transactional
    public void delete(UUID userId) {
        User user = actionableAccount(userId);
        accountDeletion.deleteHandingGroupsOn(user);
        log.info("Admin {} deleted account {}", currentUserPort.currentUserId(), userId);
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
