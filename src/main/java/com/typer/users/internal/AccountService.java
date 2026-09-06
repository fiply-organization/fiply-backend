package com.typer.users.internal;

import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserIdentity;
import com.typer.users.internal.domain.UserIdentityRepository;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AccountService {

    private static final int LOGIN_MAX_LENGTH = 20;

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;

    @Transactional
    ResolvedAccount resolveOrCreate(VerifiedIdentity identity) {
        return identityRepository.findByProviderAndSubject(identity.provider(), identity.subject())
                .map(identity1 -> new ResolvedAccount(loadUser(identity1), false))
                .orElseGet(() -> provision(identity));
    }

    private User loadUser(UserIdentity identity) {
        return userRepository.findById(identity.getUserId())
                .orElseThrow(() -> new IllegalStateException("Identity references a missing user"));
    }

    private ResolvedAccount provision(VerifiedIdentity identity) {
        String email = identity.email();
        if (email == null || email.isBlank()) {
            throw new InvalidCredentialsException("Email is required to create an account");
        }
        ResolvedAccount resolved = resolveUser(identity, email);
        identityRepository.save(
                UserIdentity.link(resolved.user().getId(), identity.provider(), identity.subject(), email));
        return resolved;
    }

    private ResolvedAccount resolveUser(VerifiedIdentity identity, String email) {
        if (identity.emailVerified()) {
            return userRepository.findByEmail(email)
                    .map(user -> new ResolvedAccount(user, false))
                    .orElseGet(() -> new ResolvedAccount(createUser(email), true));
        }
        if (userRepository.existsByEmail(email)) {
            throw new IdentityConflictException("Sign in with the method you used to create this account");
        }
        return new ResolvedAccount(createUser(email), true);
    }

    private User createUser(String email) {
        return userRepository.save(User.provision(generateLogin(email), email));
    }

    private String generateLogin(String email) {
        String base = email.substring(0, email.indexOf('@')).replaceAll("[^a-zA-Z0-9_]", "").toLowerCase();
        if (base.length() < 3) {
            base = "user" + base;
        }
        String candidate = trimmed(base, LOGIN_MAX_LENGTH);
        int suffix = 0;
        while (userRepository.existsByLogin(candidate)) {
            suffix++;
            String marker = String.valueOf(suffix);
            candidate = trimmed(base, LOGIN_MAX_LENGTH - marker.length()) + marker;
        }
        return candidate;
    }

    private static String trimmed(String base, int length) {
        return base.length() > length ? base.substring(0, length) : base;
    }
}
