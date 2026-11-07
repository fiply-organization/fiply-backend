package com.fiply.users.internal.web;

import com.fiply.users.internal.PlayerSightings;
import com.fiply.users.internal.domain.ClientKind;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PlayerSightingFilter extends OncePerRequestFilter {

    private final PlayerSightings sightings;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(request, response);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt && jwt.getToken().getSubject() != null
                && response.getStatus() < 400) {
            sightings.seen(UUID.fromString(jwt.getToken().getSubject()),
                    ClientKind.fromUserAgent(request.getHeader(HttpHeaders.USER_AGENT)));
        }
    }
}
