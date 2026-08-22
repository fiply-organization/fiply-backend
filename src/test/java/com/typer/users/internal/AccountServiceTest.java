package com.typer.users.internal;

import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserIdentity;
import com.typer.users.internal.domain.UserIdentityRepository;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.identity.Provider;
import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    UserRepository userRepository;
    @Mock
    UserIdentityRepository identityRepository;

    private AccountService service() {
        return new AccountService(userRepository, identityRepository);
    }

    @Test
    void resolveOrCreate_returnsExistingUser_whenIdentityKnown() {
        User user = User.provision("jan", "jan@example.com");
        UserIdentity identity = UserIdentity.link(user.getId(), Provider.GOOGLE, "g-1", "jan@example.com");
        when(identityRepository.findByProviderAndSubject(Provider.GOOGLE, "g-1")).thenReturn(Optional.of(identity));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(Provider.GOOGLE, "g-1", "jan@example.com", true));

        assertThat(result.user()).isSameAs(user);
        assertThat(result.created()).as("a known identity is never a fresh account").isFalse();
        verify(userRepository, never()).save(any());
    }

    @Test
    void resolveOrCreate_linksToExistingUser_whenEmailVerifiedAndKnown() {
        User existing = User.provision("jan", "jan@example.com");
        when(identityRepository.findByProviderAndSubject(Provider.APPLE, "a-1")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("jan@example.com")).thenReturn(Optional.of(existing));
        when(identityRepository.save(any(UserIdentity.class))).thenAnswer(i -> i.getArgument(0));

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(Provider.APPLE, "a-1", "jan@example.com", true));

        assertThat(result.user()).isSameAs(existing);
        assertThat(result.created())
                .as("linking a second provider to an account somebody already has is not onboarding")
                .isFalse();
        verify(userRepository, never()).save(any());
        verify(identityRepository).save(any(UserIdentity.class));
    }

    @Test
    void resolveOrCreate_createsUserAndIdentity_whenBrandNew() {
        when(identityRepository.findByProviderAndSubject(Provider.GOOGLE, "g-2")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByLogin(any())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(identityRepository.save(any(UserIdentity.class))).thenAnswer(i -> i.getArgument(0));

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(Provider.GOOGLE, "g-2", "new@example.com", true));

        assertThat(result.user().getEmail()).isEqualTo("new@example.com");
        assertThat(result.user().getLogin()).isEqualTo("new");
        assertThat(result.created()).as("this is the sign-in that should open onboarding").isTrue();
        verify(userRepository).save(any(User.class));
        verify(identityRepository).save(any(UserIdentity.class));
    }

    @Test
    void resolveOrCreate_rejectsUnverifiedEmailThatCollidesWithAccount() {
        when(identityRepository.findByProviderAndSubject(Provider.APPLE, "a-3")).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service().resolveOrCreate(
                new VerifiedIdentity(Provider.APPLE, "a-3", "taken@example.com", false)))
                .isInstanceOf(IdentityConflictException.class);
    }

    @Test
    void resolveOrCreate_rejectsMissingEmailForNewIdentity() {
        when(identityRepository.findByProviderAndSubject(Provider.APPLE, "a-4")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().resolveOrCreate(
                new VerifiedIdentity(Provider.APPLE, "a-4", null, true)))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
