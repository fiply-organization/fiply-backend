package com.typer.users.internal;

import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserIdentity;
import com.typer.users.internal.domain.UserIdentityRepository;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AccountService {

    private static final int LOGIN_MAX_BASE = 40;

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;

    @Transactional
    User resolveOrCreate(VerifiedIdentity identity) {
        return identityRepository.findByProviderAndSubject(identity.provider(), identity.subject())
                .map(existing -> loadUser(existing))
                .orElseGet(() -> provision(identity));
    }

    private User loadUser(UserIdentity identity) {
        return userRepository.findById(identity.getUserId())
                .orElseThrow(() -> new IllegalStateException("Identity references a missing user"));
    }

    private User provision(VerifiedIdentity identity) {
        String email = identity.email();
        if (email == null || email.isBlank()) {
            throw new InvalidCredentialsException("Email is required to create an account");
        }
        try {
            User user = resolveUser(identity, email);
            identityRepository.save(UserIdentity.link(user.getId(), identity.provider(), identity.subject(), email));
            return user;
        } catch (DataIntegrityViolationException e) {
            return identityRepository.findByProviderAndSubject(identity.provider(), identity.subject())
                    .map(this::loadUser)
                    .orElseThrow(() -> e);
        }
    }

    private User resolveUser(VerifiedIdentity identity, String email) {
        if (identity.emailVerified()) {
            return userRepository.findByEmail(email).orElseGet(() -> createUser(email));
        }
        if (userRepository.existsByEmail(email)) {
            throw new IdentityConflictException("Email is already associated with an account");
        }
        return createUser(email);
    }

    private User createUser(String email) {
        return userRepository.save(User.provision(generateLogin(email), email));
    }

    private String generateLogin(String email) {
        String base = email.substring(0, email.indexOf('@')).replaceAll("[^a-zA-Z0-9_]", "").toLowerCase();
        if (base.length() < 3) {
            base = "user" + base;
        }
        if (base.length() > LOGIN_MAX_BASE) {
            base = base.substring(0, LOGIN_MAX_BASE);
        }
        String candidate = base;
        int suffix = 0;
        while (userRepository.existsByLogin(candidate)) {
            suffix++;
            candidate = base + suffix;
        }
        return candidate;
    }
}
