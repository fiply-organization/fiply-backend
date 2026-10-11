package com.fiply.users.internal.identity.social;

import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestOperations;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Set;

abstract class JwksIdentityVerifier implements SocialIdentityVerifier {

    private static final String EMAIL = "email";
    private static final String EMAIL_VERIFIED = "email_verified";
    private static final Duration JWKS_CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration JWKS_READ_TIMEOUT = Duration.ofSeconds(5);

    private final JwtDecoder decoder;

    protected JwksIdentityVerifier(String jwkSetUri, Set<String> issuers, List<String> audiences) {
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                .restOperations(jwksRestOperations())
                .build();
        nimbus.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(),
                issuerValidator(issuers),
                audienceValidator(audiences)));
        this.decoder = nimbus;
    }

    private static RestOperations jwksRestOperations() {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(JWKS_CONNECT_TIMEOUT).build());
        requestFactory.setReadTimeout(JWKS_READ_TIMEOUT);
        return new RestTemplate(requestFactory);
    }

    @Override
    public VerifiedIdentity verify(String idToken) {
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException e) {
            throw new InvalidCredentialsException("Invalid " + provider() + " identity token");
        }
        return new VerifiedIdentity(provider(), jwt.getSubject(), jwt.getClaimAsString(EMAIL), emailVerified(jwt));
    }

    private static OAuth2TokenValidator<Jwt> issuerValidator(Set<String> issuers) {
        return jwt -> jwt.getIssuer() != null && issuers.contains(jwt.getIssuer().toString())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Unexpected token issuer", null));
    }

    private static OAuth2TokenValidator<Jwt> audienceValidator(List<String> audiences) {
        return jwt -> jwt.getAudience() != null && jwt.getAudience().stream().anyMatch(audiences::contains)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Unexpected token audience", null));
    }

    private boolean emailVerified(Jwt jwt) {
        Object raw = jwt.getClaims().get(EMAIL_VERIFIED);
        return raw != null && Boolean.parseBoolean(String.valueOf(raw));
    }
}
