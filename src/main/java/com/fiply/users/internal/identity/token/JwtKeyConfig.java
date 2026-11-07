package com.fiply.users.internal.identity.token;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.OAuthClientProperties;
import com.fiply.users.internal.identity.ReviewAccountProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

@Slf4j
@Configuration
@EnableConfigurationProperties({AuthProperties.class, OAuthClientProperties.class, ReviewAccountProperties.class})
class JwtKeyConfig {

    private static final String KEY_ID = "fiply-auth";

    @Bean
    RSAKey authRsaKey(AuthProperties properties) {
        KeyPair keyPair = loadOrGenerate(properties.rsaPrivateKey());
        return new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                .privateKey(keyPair.getPrivate())
                .keyID(KEY_ID)
                .build();
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey authRsaKey) {
        JWKSource<SecurityContext> source = new ImmutableJWKSet<>(new JWKSet(authRsaKey));
        return new NimbusJwtEncoder(source);
    }

    @Bean
    JwtDecoder jwtDecoder(RSAKey authRsaKey, AuthProperties properties) throws JOSEException {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(authRsaKey.toRSAPublicKey()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }

    private KeyPair loadOrGenerate(String pem) {
        if (pem == null || pem.isBlank()) {
            log.warn("app.auth.rsa-private-key is not set - generating an ephemeral RSA keypair; issued access tokens will not survive a restart");
            return generate();
        }
        return fromPem(pem);
    }

    private KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate an RSA keypair", e);
        }
    }

    private KeyPair fromPem(String pem) {
        try {
            String body = pem
                    .replaceAll("-----BEGIN (RSA )?PRIVATE KEY-----", "")
                    .replaceAll("-----END (RSA )?PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(body.getBytes(StandardCharsets.UTF_8));
            KeyFactory factory = KeyFactory.getInstance("RSA");
            RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) factory.generatePrivate(new PKCS8EncodedKeySpec(der));
            RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            return new KeyPair(publicKey, privateKey);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load app.auth.rsa-private-key (expected a PKCS#8 PEM private key)", e);
        }
    }
}
