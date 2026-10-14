package com.fiply.users.internal.identity.token;

import com.fiply.users.internal.identity.AuthProperties;
import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtKeyConfigTest {

    private static final String ISSUER = "https://api.fiply.test";

    private static AuthProperties withKey(String pem) {
        return new AuthProperties(ISSUER, null, null, null, null, null, null, pem, null, null);
    }

    private static String pkcs8Pem(KeyPair keyPair) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes())
                .encodeToString(keyPair.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n";
    }

    @Test
    void theProductionKeyFromPemSignsTokensItsOwnDecoderAccepts() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keyPair = generator.generateKeyPair();
        JwtKeyConfig config = new JwtKeyConfig();
        AuthProperties properties = withKey(pkcs8Pem(keyPair));

        RSAKey key = config.authRsaKey(properties);
        Jwt issued = config.jwtEncoder(key).encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).build(),
                JwtClaimsSet.builder().issuer(ISSUER).subject("player").issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(60)).build()));

        assertThat(key.toRSAPublicKey()).as("the public half is derived from the private key, not generated anew")
                .isEqualTo(keyPair.getPublic());
        assertThat(config.jwtDecoder(key, properties).decode(issued.getTokenValue()).getSubject()).isEqualTo("player");
    }

    @Test
    void aBrokenKeyStopsTheStartLoudly() {
        assertThatThrownBy(() -> new JwtKeyConfig().authRsaKey(withKey("-----BEGIN PRIVATE KEY-----\nnot-a-key\n")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PKCS#8");
    }
}
