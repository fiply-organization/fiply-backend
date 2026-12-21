package com.fiply.petitions.internal.web;

import com.fiply.shared.events.AdminActionEvent;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

@Component("petitionsAdminActions")
@RequiredArgsConstructor
class AdminActions {

    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final Clock clock;

    void record(String action, String targetType, Object targetId, @Nullable String detail) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
            throw new IllegalStateException("Authenticated JWT required to resolve the admin");
        }
        UUID adminId = UUID.fromString(token.getToken().getSubject());
        transactions.executeWithoutResult(status -> eventPublisher.publishEvent(
                AdminActionEvent.of(adminId, action, targetType, targetId, detail, OffsetDateTime.now(clock))));
    }
}
