package com.typer.groups.internal.adapter;

import com.typer.users.UserView;
import com.typer.users.UsersApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtCurrentUserAdapterTest {

    @Mock
    UsersApi usersApi;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentUserId_provisionsFromJwtClaims() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("kc-sub")
                .claim("preferred_username", "jan")
                .claim("email", "jan@example.com")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        when(usersApi.getOrProvision("kc-sub", "jan", "jan@example.com"))
                .thenReturn(new UserView(userId, "kc-sub", "jan"));

        assertThat(new JwtCurrentUserAdapter(usersApi).currentUserId()).isEqualTo(userId);
    }

    @Test
    void currentUserId_withoutJwt_throws() {
        assertThatThrownBy(() -> new JwtCurrentUserAdapter(usersApi).currentUserId())
                .isInstanceOf(IllegalStateException.class);
    }
}
