package com.fiply.users.internal;

import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentity;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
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
    ResolvedAccount resolveOrCreate(VerifiedIdentity identity, Language languageOfNewcomer) {
        return identityRepository.findByProviderAndSubject(identity.provider(), identity.subject())
                .map(identity1 -> new ResolvedAccount(loadUser(identity1), false))
                .orElseGet(() -> provision(identity, languageOfNewcomer));
    }

    private User loadUser(UserIdentity identity) {
        return userRepository.findById(identity.getUserId())
                .orElseThrow(() -> new IllegalStateException("Identity references a missing user"));
    }

    private ResolvedAccount provision(VerifiedIdentity identity, Language languageOfNewcomer) {
        String email = identity.email();
        if (email == null || email.isBlank()) {
            throw new InvalidCredentialsException("Email is required to create an account");
        }
        ResolvedAccount resolved = resolveUser(identity, email, languageOfNewcomer);
        identityRepository.save(
                UserIdentity.link(resolved.user().getId(), identity.provider(), identity.subject(), email));
        return resolved;
    }

    private ResolvedAccount resolveUser(VerifiedIdentity identity, String email, Language languageOfNewcomer) {
        if (identity.emailVerified()) {
            return userRepository.findByEmail(email)
                    .map(user -> new ResolvedAccount(user, false))
                    .orElseGet(() -> new ResolvedAccount(createUser(email, languageOfNewcomer), true));
        }
        if (userRepository.existsByEmail(email)) {
            throw new IdentityConflictException("Sign in with the method you used to create this account");
        }
        throw new InvalidCredentialsException("The provider does not vouch for the address");
    }

    private User createUser(String email, Language language) {
        return userRepository.save(User.provision(generateLogin(email), email, language));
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
