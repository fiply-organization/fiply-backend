package com.fiply.users.internal.identity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
class SuspendedAccountFilter extends OncePerRequestFilter {

    static final String REASON = "ACCOUNT_SUSPENDED";
    static final String DELETED_REASON = "ACCOUNT_DELETED";

    private final SuspendedAccounts suspendedAccounts;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        SuspendedAccounts.Block block = authentication instanceof JwtAuthenticationToken token
                ? suspendedAccounts.blockOf(token.getToken().getSubject())
                : SuspendedAccounts.Block.NONE;
        switch (block) {
            case SUSPENDED -> refuse(response, HttpStatus.FORBIDDEN, "The account is suspended", REASON);
            case DELETED -> refuse(response, HttpStatus.UNAUTHORIZED, "The account is deleted", DELETED_REASON);
            case NONE -> chain.doFilter(request, response);
        }
    }

    private void refuse(HttpServletResponse response, HttpStatus status, String detail, String reason)
            throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("reason", reason);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problem);
    }
}
