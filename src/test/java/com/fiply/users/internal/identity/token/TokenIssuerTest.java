package com.fiply.users.internal.identity.token;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.identity.AuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TokenIssuerTest {

    private static final Instant NOW = Instant.parse("2026-07-18T10:00:00Z");
    private static final String ISSUER = "https://api.fiply.test";

    private final KeyPair keyPair = generateKeyPair();
    private final JwtDecoder decoder = contentOnlyDecoder();
    private final TokenIssuer issuer = new TokenIssuer(encoder(), properties(), Clock.fixed(NOW, ZoneOffset.UTC));

    private JwtDecoder contentOnlyDecoder() {
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withPublicKey((RSAPublicKey) keyPair.getPublic()).build();
        nimbus.setJwtValidator(token -> OAuth2TokenValidatorResult.success());
        return nimbus;
    }

    @Test
    void issueAccessToken_carriesIdentityClaims() {
        User user = User.provision("jan", "jan@example.com", Language.EN);

        UUID session = UUID.randomUUID();
        Jwt jwt = decoder.decode(issuer.issueAccessToken(user, session));

        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("preferred_username")).isEqualTo("jan");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("jan@example.com");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER");
        assertThat(jwt.getClaimAsString("sid"))
                .as("the refresh token issued with it, so an email change can keep this session and end the rest")
                .isEqualTo(session.toString());
        assertThat(jwt.getIssuer().toString()).isEqualTo(ISSUER);
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
    }

    private JwtEncoder encoder() {
        RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                .privateKey((RSAPrivateKey) keyPair.getPrivate())
                .keyID("test")
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(rsaKey)));
    }

    private AuthProperties properties() {
        return new AuthProperties(ISSUER, Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofSeconds(30),
                Duration.ofMinutes(10), Duration.ofMinutes(30), "noreply@fiply.test", null,
                new AuthProperties.CodeSends(5, Duration.ofHours(1), Duration.ofSeconds(60)), new AuthProperties.Cookie(true, "Strict"));
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
