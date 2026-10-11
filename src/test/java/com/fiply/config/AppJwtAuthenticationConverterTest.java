package com.fiply.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AppJwtAuthenticationConverterTest {

    private final AppJwtAuthenticationConverter converter = new AppJwtAuthenticationConverter();

    @Test
    void convert_mapsRolesToPrefixedAuthorities() {
        Jwt jwt = jwtBuilder()
                .claim("roles", List.of("user", "admin"))
                .build();

        JwtAuthenticationToken token = (JwtAuthenticationToken) converter.convert(jwt);

        assertThat(token.getName()).isEqualTo("00000000-0000-0000-0000-000000000001");
        assertThat(token.getAuthorities())
                .containsExactlyInAnyOrder(
                        new SimpleGrantedAuthority("ROLE_USER"),
                        new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    @Test
    void convert_withoutRoles_hasNoAuthorities() {
        Jwt jwt = jwtBuilder().build();

        JwtAuthenticationToken token = (JwtAuthenticationToken) converter.convert(jwt);

        assertThat(token.getAuthorities()).isEmpty();
    }

    private static Jwt.Builder jwtBuilder() {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("00000000-0000-0000-0000-000000000001");
    }
}
