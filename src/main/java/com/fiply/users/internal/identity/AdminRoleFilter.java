package com.fiply.users.internal.identity;

import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserRepository;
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
import org.springframework.web.util.UrlPathHelper;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class AdminRoleFilter extends OncePerRequestFilter {

    private static final String ADMIN_PATHS = "/api/admin/";

    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final ReviewAccountProperties reviewAccount;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !UrlPathHelper.defaultInstance.getPathWithinApplication(request).startsWith(ADMIN_PATHS);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token && !stillAdmin(token.getToken().getSubject())) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getWriter(),
                    ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "The account is no longer an admin"));
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean stillAdmin(String subject) {
        try {
            return userRepository.findById(UUID.fromString(subject))
                    .filter(user -> !user.isDeleted() && !user.isSuspended())
                    .filter(user -> !reviewAccount.isReviewAccount(user.getEmail()))
                    .map(User::isAdmin)
                    .orElse(false);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
