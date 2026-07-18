package com.typer.users.internal.identity.social;

import com.typer.users.internal.identity.OAuthClientProperties;
import com.typer.users.internal.identity.Provider;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
class AppleIdentityVerifier extends JwksIdentityVerifier {

    private static final String JWK_SET_URI = "https://appleid.apple.com/auth/keys";
    private static final Set<String> ISSUERS = Set.of("https://appleid.apple.com");

    AppleIdentityVerifier(OAuthClientProperties properties) {
        super(JWK_SET_URI, ISSUERS, properties.appleClientIds());
    }

    @Override
    public Provider provider() {
        return Provider.APPLE;
    }
}
