package com.typer.users.internal;

import com.typer.users.UserView;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsersApiImplTest {

    private static final String EXTERNAL_ID = "kc-sub-123";
    private static final String LOGIN = "jan";
    private static final String EMAIL = "jan@example.com";

    @Mock
    UserRepository userRepository;

    @InjectMocks
    UsersApiImpl usersApi;

    @Test
    void getOrProvision_returnsExistingUser_withoutSaving() {
        User existing = User.provision(EXTERNAL_ID, LOGIN, EMAIL);
        when(userRepository.findByExternalId(EXTERNAL_ID)).thenReturn(Optional.of(existing));

        UserView view = usersApi.getOrProvision(EXTERNAL_ID, LOGIN, EMAIL);

        assertThat(view.id()).isEqualTo(existing.getId());
        assertThat(view.externalId()).isEqualTo(EXTERNAL_ID);
        assertThat(view.login()).isEqualTo(LOGIN);
        verify(userRepository, never()).save(any());
    }

    @Test
    void getOrProvision_provisionsNewUser_whenAbsent() {
        when(userRepository.findByExternalId(EXTERNAL_ID)).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserView view = usersApi.getOrProvision(EXTERNAL_ID, LOGIN, EMAIL);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getExternalId()).isEqualTo(EXTERNAL_ID);
        assertThat(saved.getValue().getLogin()).isEqualTo(LOGIN);
        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(view.externalId()).isEqualTo(EXTERNAL_ID);
        assertThat(view.login()).isEqualTo(LOGIN);
    }

    @Test
    void getOrProvision_onConcurrentInsert_refetchesExisting() {
        User existing = User.provision(EXTERNAL_ID, LOGIN, EMAIL);
        when(userRepository.findByExternalId(EXTERNAL_ID))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existing));
        when(userRepository.save(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate external_id"));

        UserView view = usersApi.getOrProvision(EXTERNAL_ID, LOGIN, EMAIL);

        assertThat(view.id()).isEqualTo(existing.getId());
        verify(userRepository).save(any(User.class));
    }
}
