package com.fiply.users.internal.adapter;

import com.fiply.users.internal.identity.Tokens;
import com.fiply.users.internal.port.CurrentUserPort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component("usersCurrentUserAdapter")
class JwtCurrentUserAdapter implements CurrentUserPort {

    @Override
    public UUID currentUserId() {
        return UUID.fromString(currentJwt().getSubject());
    }

    @Override
    public Optional<UUID> currentSessionId() {
        return Optional.ofNullable(currentJwt().getClaimAsString(Tokens.SESSION_CLAIM)).map(UUID::fromString);
    }

    private static Jwt currentJwt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new IllegalStateException("Authenticated JWT required to resolve current user");
        }
        return jwtAuthentication.getToken();
    }
}
