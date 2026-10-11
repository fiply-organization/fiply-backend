package com.fiply.users.internal.identity.social;

import com.fiply.users.internal.identity.OAuthClientProperties;
import com.fiply.users.internal.identity.Provider;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
class GoogleIdentityVerifier extends JwksIdentityVerifier {

    private static final String JWK_SET_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");

    GoogleIdentityVerifier(OAuthClientProperties properties) {
        super(JWK_SET_URI, ISSUERS, properties.googleClientIds());
    }

    @Override
    public Provider provider() {
        return Provider.GOOGLE;
    }
}
