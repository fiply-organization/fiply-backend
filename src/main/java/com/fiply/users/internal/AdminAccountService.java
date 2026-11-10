package com.fiply.users.internal;

import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.SuspendedAccounts;
import com.fiply.users.internal.port.CurrentUserPort;
import com.fiply.shared.LogMasking;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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
        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now));
        afterCommit(() -> suspendedAccounts.mark(userId));
        log.info("Admin {} suspended account {}", currentUserPort.currentUserId(), userId);
    }

    @Transactional
    public void reinstate(UUID userId) {
        User user = actionableAccount(userId);
        user.reinstate();
        afterCommit(() -> suspendedAccounts.clear(userId));
        log.info("Admin {} reinstated account {}", currentUserPort.currentUserId(), userId);
    }

    @Transactional
    public void delete(UUID userId) {
        User user = actionableAccount(userId);
        accountDeletion.deleteHandingGroupsOn(user);
        afterCommit(() -> suspendedAccounts.clear(userId));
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

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    log.error("Committed account change but could not update the suspension marker: {}",
                            LogMasking.describe(e));
                }
            }
        });
    }
}
