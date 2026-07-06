package com.typer.predictions.internal.adapter;

import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.users.UsersApi;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component("predictionsCurrentUserAdapter")
@RequiredArgsConstructor
class JwtCurrentUserAdapter implements CurrentUserPort {

    private static final String PREFERRED_USERNAME = "preferred_username";
    private static final String EMAIL = "email";

    private final UsersApi usersApi;

    @Override
    public UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new IllegalStateException("Authenticated JWT required to resolve current user");
        }
        Jwt jwt = jwtAuthentication.getToken();
        return usersApi.getOrProvision(
                jwt.getSubject(),
                jwt.getClaimAsString(PREFERRED_USERNAME),
                jwt.getClaimAsString(EMAIL)
        ).id();
    }
}
