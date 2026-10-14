package com.fiply.users.internal.identity.social;

import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwksIdentityVerifierTest {

    private static final String ISSUER = "https://accounts.google.com";
    private static final String CLIENT_ID = "fiply-app.apps.googleusercontent.com";

    private static HttpServer jwks;
    private static RSAKey signingKey;
    private static RSAKey strangerKey;
    private static JwksIdentityVerifier verifier;

    static class TestVerifier extends JwksIdentityVerifier {

        TestVerifier(String jwkSetUri) {
            super(jwkSetUri, Set.of(ISSUER, "accounts.google.com"), List.of(CLIENT_ID));
        }

        @Override
        public Provider provider() {
            return Provider.GOOGLE;
        }
    }

    @BeforeAll
    static void startJwks() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID("published").generate();
        strangerKey = new RSAKeyGenerator(2048).keyID("published").generate();
        byte[] body = new JWKSet(signingKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        jwks = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        jwks.createContext("/certs", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        jwks.start();
        verifier = new TestVerifier("http://127.0.0.1:" + jwks.getAddress().getPort() + "/certs");
    }

    @AfterAll
    static void stopJwks() {
        jwks.stop(0);
    }

    private static String token(RSAKey key, Consumer<JWTClaimsSet.Builder> tweak) throws JOSEException {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(CLIENT_ID)
                .subject("google-subject-1")
                .claim("email", "Player@Example.com")
                .claim("email_verified", true)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(600)));
        tweak.accept(claims);
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static String token(Consumer<JWTClaimsSet.Builder> tweak) throws JOSEException {
        return token(signingKey, tweak);
    }

    @Test
    void aGenuineTokenGivesTheSubjectAndTheVerifiedAddress() throws Exception {
        VerifiedIdentity identity = verifier.verify(token(claims -> { }));

        assertThat(identity.provider()).isEqualTo(Provider.GOOGLE);
        assertThat(identity.subject()).isEqualTo("google-subject-1");
        assertThat(identity.email()).isEqualTo("player@example.com");
        assertThat(identity.emailVerified()).isTrue();
    }

    @Test
    void aTokenIssuedForAnotherAppIsRejected() throws Exception {
        String foreign = token(claims -> claims.audience("someone-elses-app.apps.googleusercontent.com"));

        assertThatThrownBy(() -> verifier.verify(foreign))
                .as("accepting another app's token would let that app sign players in here")
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void aTokenFromAnotherIssuerIsRejected() throws Exception {
        String foreign = token(claims -> claims.issuer("https://evil.example.com"));

        assertThatThrownBy(() -> verifier.verify(foreign)).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void anExpiredTokenIsRejected() throws Exception {
        Instant past = Instant.now().minusSeconds(3600);
        String expired = token(claims -> claims.issueTime(Date.from(past.minusSeconds(600)))
                .expirationTime(Date.from(past)));

        assertThatThrownBy(() -> verifier.verify(expired)).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void aTokenSignedWithAKeyTheProviderNeverPublishedIsRejected() throws Exception {
        String forged = token(strangerKey, claims -> { });

        assertThatThrownBy(() -> verifier.verify(forged)).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void appleSendsTheVerifiedFlagAsTextAndThatCountsToo() throws Exception {
        assertThat(verifier.verify(token(claims -> claims.claim("email_verified", "true"))).emailVerified())
                .isTrue();
    }

    @Test
    void anUnverifiedOrMissingFlagNeverCountsAsVerified() throws Exception {
        assertThat(verifier.verify(token(claims -> claims.claim("email_verified", "false"))).emailVerified())
                .isFalse();
        assertThat(verifier.verify(token(claims -> claims.claim("email_verified", false))).emailVerified())
                .isFalse();
        assertThat(verifier.verify(token(claims -> claims.claim("email_verified", null))).emailVerified())
                .as("no flag means the provider did not vouch for the address")
                .isFalse();
    }
}
