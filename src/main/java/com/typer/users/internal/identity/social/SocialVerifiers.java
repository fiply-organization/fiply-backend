package com.typer.users.internal.identity.social;

import com.typer.users.internal.identity.Provider;
import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class SocialVerifiers {

    private final Map<Provider, SocialIdentityVerifier> byProvider;

    SocialVerifiers(List<SocialIdentityVerifier> verifiers) {
        this.byProvider = verifiers.stream()
                .collect(Collectors.toUnmodifiableMap(SocialIdentityVerifier::provider, Function.identity()));
    }

    public VerifiedIdentity verify(Provider provider, String idToken) {
        SocialIdentityVerifier verifier = byProvider.get(provider);
        if (verifier == null) {
            throw new InvalidCredentialsException("Unsupported social provider");
        }
        return verifier.verify(idToken);
    }
}
