package com.typer.users.internal;

import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.identity.AuthTokens;
import com.typer.users.internal.identity.IdentityProvider;
import com.typer.users.internal.identity.NewIdentity;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.web.dto.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    IdentityProvider identityProvider;

    @Mock
    UserRepository userRepository;

    @InjectMocks
    AuthService authService;

    private static final String EMAIL = "jan@example.com";
    private static final String LOGIN = "jan";
    private static final String PASSWORD = "Haslo12345";
    private static final String EXTERNAL_ID = "kc-sub-123";

    private final AuthTokens tokens = new AuthTokens("access", "refresh", 300L, 1800L, "Bearer");

    private RegisterRequest registerRequest() {
        return new RegisterRequest(EMAIL, LOGIN, PASSWORD);
    }

    @Test
    void register_createsIdentityThenUser_andReturnsTokens() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(userRepository.existsByLogin(LOGIN)).thenReturn(false);
        when(identityProvider.createUser(new NewIdentity(EMAIL, LOGIN, PASSWORD))).thenReturn(EXTERNAL_ID);
        when(identityProvider.authenticate(LOGIN, PASSWORD)).thenReturn(tokens);

        AuthTokens result = authService.register(registerRequest());

        assertThat(result).isEqualTo(tokens);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getExternalId()).isEqualTo(EXTERNAL_ID);
        assertThat(saved.getValue().getLogin()).isEqualTo(LOGIN);
        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);

        verify(identityProvider, never()).deleteUser(EXTERNAL_ID);
    }

    @Test
    void register_whenEmailTaken_throwsConflict_andTouchesNoProvider() {
        RegisterRequest request = registerRequest();
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IdentityConflictException.class);

        verify(identityProvider, never()).createUser(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_whenLoginTaken_throwsConflict_andNeverCreatesIdentity() {
        RegisterRequest request = registerRequest();
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(userRepository.existsByLogin(LOGIN)).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IdentityConflictException.class);

        verify(identityProvider, never()).createUser(any());
    }

    @Test
    void register_whenDomainSaveFails_compensatesByDeletingIdentity() {
        RegisterRequest request = registerRequest();
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(userRepository.existsByLogin(LOGIN)).thenReturn(false);
        when(identityProvider.createUser(new NewIdentity(EMAIL, LOGIN, PASSWORD))).thenReturn(EXTERNAL_ID);
        when(userRepository.save(any()))
                .thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("db down");

        verify(identityProvider).deleteUser(EXTERNAL_ID);
        verify(identityProvider, never()).authenticate(LOGIN, PASSWORD);
    }

    @Test
    void login_delegatesToIdentityProvider() {
        when(identityProvider.authenticate(LOGIN, PASSWORD)).thenReturn(tokens);

        assertThat(authService.login(LOGIN, PASSWORD)).isEqualTo(tokens);
    }

    @Test
    void refresh_delegatesToIdentityProvider() {
        when(identityProvider.refresh("refresh-token")).thenReturn(tokens);

        assertThat(authService.refresh("refresh-token")).isEqualTo(tokens);
    }
}
