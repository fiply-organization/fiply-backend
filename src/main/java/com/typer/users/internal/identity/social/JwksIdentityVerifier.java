package com.typer.users.internal.identity.social;

import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.util.List;
import java.util.Set;

abstract class JwksIdentityVerifier implements SocialIdentityVerifier {

    private static final String EMAIL = "email";
    private static final String EMAIL_VERIFIED = "email_verified";

    private final JwtDecoder decoder;

    protected JwksIdentityVerifier(String jwkSetUri, Set<String> issuers, List<String> audiences) {
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        nimbus.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(),
                issuerValidator(issuers),
                audienceValidator(audiences)));
        this.decoder = nimbus;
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
