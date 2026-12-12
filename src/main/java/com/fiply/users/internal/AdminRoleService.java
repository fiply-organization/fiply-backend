package com.fiply.users.internal;

import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import com.fiply.shared.events.AdminActionEvent;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.EmailCodeService;
import com.fiply.users.internal.identity.ReviewAccountProperties;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminRoleService {

    private final UserRepository userRepository;
    private final EmailCodeService emailCodeService;
    private final CurrentUserPort currentUserPort;
    private final MailQueue mailQueue;
    private final MessageSource messages;
    private final ReviewAccountProperties reviewAccount;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public void sendCode() {
        User admin = currentAdmin();
        emailCodeService.startAdminRoleCheck(admin.getEmail(), admin.getId());
    }

    @Transactional(noRollbackFor = AdminActionRefusedException.class)
    public void change(UUID userId, UserGlobalRole role, String code) {
        User admin = currentAdmin();
        if (admin.getId().equals(userId)) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.OWN_ACCOUNT,
                    "An admin cannot change their own role");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new PlayerNotFoundException(userId));
        if (user.isDeleted()) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.ACCOUNT_DELETED,
                    "Account " + userId + " is already deleted");
        }
        if (role == UserGlobalRole.ADMIN && user.isSuspended()) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.ACCOUNT_SUSPENDED,
                    "A suspended account cannot become an admin");
        }
        if (role == UserGlobalRole.ADMIN && reviewAccount.isReviewAccount(user.getEmail())) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.REVIEW_ACCOUNT,
                    "The store review account signs in with a shared code and cannot become an admin");
        }
        try {
            emailCodeService.confirmAdminRole(admin.getEmail(), code, admin.getId());
        } catch (InvalidCredentialsException e) {
            throw new AdminActionRefusedException(AdminActionRefusedException.Reason.INVALID_CODE,
                    "The confirmation code is wrong or has expired");
        }
        if (user.getRole() == role) {
            return;
        }
        user.changeRole(role);
        eventPublisher.publishEvent(AdminActionEvent.of(admin.getId(), "CHANGE_ROLE", "USER", userId, role.name(),
                OffsetDateTime.now(clock)));
        log.info("Admin {} changed the role of account {} to {}", admin.getId(), userId, role);
        String key = role == UserGlobalRole.ADMIN ? "mail.roleGranted" : "mail.roleRevoked";
        Locale locale = user.getLanguage().locale();
        BrandedMail notice = BrandedMail.notice(user.getEmail(), locale,
                messages.getMessage(key + ".subject", null, locale),
                messages.getMessage(key + ".heading", null, locale),
                messages.getMessage(key + ".intro", null, locale),
                List.of(messages.getMessage("mail.roleChange.note", null, locale)));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                mailQueue.enqueue(notice);
            }
        });
    }

    private User currentAdmin() {
        UUID adminId = currentUserPort.currentUserId();
        return userRepository.findById(adminId).orElseThrow(() -> new PlayerNotFoundException(adminId));
    }
}
