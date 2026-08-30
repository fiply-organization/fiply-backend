package com.typer.achievements.internal.adapter;

import com.typer.achievements.internal.port.CurrentUserPort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component("achievementsCurrentUserAdapter")
class JwtCurrentUserAdapter implements CurrentUserPort {

    @Override
    public UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new IllegalStateException("Authenticated JWT required to resolve current user");
        }
        return UUID.fromString(jwtAuthentication.getToken().getSubject());
    }
}
