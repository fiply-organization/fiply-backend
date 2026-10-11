package com.fiply.users.internal.identity.token;

import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.Tokens;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class TokenIssuer {

    private static final String PREFERRED_USERNAME = "preferred_username";
    private static final String EMAIL = "email";
    private static final String ROLES = "roles";

    private final JwtEncoder jwtEncoder;
    private final AuthProperties properties;
    private final Clock clock;

    String issueAccessToken(User user, UUID sessionId) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTtl()))
                .subject(user.getId().toString())
                .claim(PREFERRED_USERNAME, user.getLogin())
                .claim(EMAIL, user.getEmail())
                .claim(ROLES, List.of(user.getRole().name()))
                .claim(Tokens.SESSION_CLAIM, sessionId.toString())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}
