package com.typer.users.internal;

import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.identity.AuthTokens;
import com.typer.users.internal.identity.IdentityProvider;
import com.typer.users.internal.identity.NewIdentity;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.web.dto.RegisterRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final IdentityProvider identityProvider;
    private final UserRepository userRepository;

    public AuthTokens register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new IdentityConflictException("Email is already in use");
        }
        if (userRepository.existsByLogin(request.login())) {
            throw new IdentityConflictException("Login is already in use");
        }

        String externalId = identityProvider.createUser(
                new NewIdentity(request.email(), request.login(), request.password()));
        try {
            userRepository.save(User.provision(externalId, request.login(), request.email()));
        } catch (RuntimeException e) {
            log.error("Domain user provisioning failed for externalId={}, rolling back identity", externalId);
            identityProvider.deleteUser(externalId);
            throw e;
        }

        return identityProvider.authenticate(request.login(), request.password());
    }

    public AuthTokens login(String usernameOrEmail, String password) {
        return identityProvider.authenticate(usernameOrEmail, password);
    }

    public AuthTokens refresh(String refreshToken) {
        return identityProvider.refresh(refreshToken);
    }
}
