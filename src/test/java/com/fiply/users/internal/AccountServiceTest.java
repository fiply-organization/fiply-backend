package com.fiply.users.internal;

import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentity;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.users.internal.web.dto.ChangeLoginRequest;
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
        User user = User.provision("jan", "jan@example.com", Language.EN);
        UserIdentity identity = UserIdentity.link(user.getId(), Provider.GOOGLE, "g-1", "jan@example.com");
        when(identityRepository.findByProviderAndSubject(Provider.GOOGLE, "g-1")).thenReturn(Optional.of(identity));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(Provider.GOOGLE, "g-1", "jan@example.com", true), Language.EN);

        assertThat(result.user()).isSameAs(user);
        assertThat(result.created()).as("a known identity is never a fresh account").isFalse();
        verify(userRepository, never()).save(any());
    }

    @Test
    void resolveOrCreate_linksToExistingUser_whenEmailVerifiedAndKnown() {
        User existing = User.provision("jan", "jan@example.com", Language.EN);
        when(identityRepository.findByProviderAndSubject(Provider.APPLE, "a-1")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("jan@example.com")).thenReturn(Optional.of(existing));
        when(identityRepository.save(any(UserIdentity.class))).thenAnswer(i -> i.getArgument(0));

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(Provider.APPLE, "a-1", "jan@example.com", true), Language.EN);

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

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(Provider.GOOGLE, "g-2", "new@example.com", true), Language.EN);

        assertThat(result.user().getEmail()).isEqualTo("new@example.com");
        assertThat(result.user().getLogin()).isEqualTo("new");
        assertThat(result.user().getLanguage()).isEqualTo(Language.EN);
        assertThat(result.created()).as("this is the sign-in that should open onboarding").isTrue();
        verify(userRepository).save(any(User.class));
        verify(identityRepository).save(any(UserIdentity.class));
    }

    @Test
    void resolveOrCreate_startsANewAccountInTheLanguageOfTheSignIn() {
        when(identityRepository.findByProviderAndSubject(Provider.EMAIL, "nowy@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("nowy@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByLogin(any())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(identityRepository.save(any(UserIdentity.class))).thenAnswer(i -> i.getArgument(0));

        ResolvedAccount result = service().resolveOrCreate(
                new VerifiedIdentity(Provider.EMAIL, "nowy@example.com", "nowy@example.com", true), Language.PL);

        assertThat(result.user().getLanguage()).isEqualTo(Language.PL);
    }

    @Test
    void resolveOrCreate_keepsTheLanguageOfAnExistingAccount() {
        User existing = User.provision("jan", "jan@example.com", Language.EN);
        when(identityRepository.findByProviderAndSubject(Provider.APPLE, "a-9")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("jan@example.com")).thenReturn(Optional.of(existing));
        when(identityRepository.save(any(UserIdentity.class))).thenAnswer(i -> i.getArgument(0));

        ResolvedAccount result = service().resolveOrCreate(
                new VerifiedIdentity(Provider.APPLE, "a-9", "jan@example.com", true), Language.PL);

        assertThat(result.user().getLanguage()).isEqualTo(Language.EN);
    }

    @Test
    void resolveOrCreate_generatesANicknameTheChangeEndpointWouldAccept() {
        when(identityRepository.findByProviderAndSubject(Provider.GOOGLE, "g-5")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(any())).thenReturn(Optional.empty());
        when(userRepository.existsByLogin(any())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(identityRepository.save(any(UserIdentity.class))).thenAnswer(i -> i.getArgument(0));

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(
                Provider.GOOGLE, "g-5", "bardzodlugieimieinazwisko1990@example.com", true), Language.EN);

        assertThat(result.user().getLogin())
                .as("a name we generate must be a name the player can save back unchanged")
                .matches(changeLoginPattern())
                .hasSizeLessThanOrEqualTo(20);
        assertThat(result.user().isLoginGenerated())
                .as("onboarding needs to know the nickname is still ours, not the player's")
                .isTrue();
    }

    @Test
    void resolveOrCreate_keepsTheNicknameShortEvenWhenTheFirstChoiceIsTaken() {
        when(identityRepository.findByProviderAndSubject(Provider.GOOGLE, "g-6")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(any())).thenReturn(Optional.empty());
        when(userRepository.existsByLogin(any())).thenReturn(true, true, false);
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(identityRepository.save(any(UserIdentity.class))).thenAnswer(i -> i.getArgument(0));

        ResolvedAccount result = service().resolveOrCreate(new VerifiedIdentity(
                Provider.GOOGLE, "g-6", "bardzodlugieimieinazwisko1990@example.com", true), Language.EN);

        assertThat(result.user().getLogin())
                .as("the collision suffix has to fit inside the limit, not push past it")
                .matches(changeLoginPattern())
                .hasSizeLessThanOrEqualTo(20)
                .endsWith("2");
    }

    private static String changeLoginPattern() {
        try {
            return ChangeLoginRequest.class.getDeclaredField("login")
                    .getAnnotation(jakarta.validation.constraints.Pattern.class)
                    .regexp();
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void resolveOrCreate_rejectsUnverifiedEmailThatCollidesWithAccount() {
        when(identityRepository.findByProviderAndSubject(Provider.APPLE, "a-3")).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service().resolveOrCreate(
                new VerifiedIdentity(Provider.APPLE, "a-3", "taken@example.com", false), Language.EN))
                .isInstanceOf(IdentityConflictException.class);
    }

    @Test
    void resolveOrCreate_unverifiedEmailNobodyUsesYet_createsNoAccount() {
        when(identityRepository.findByProviderAndSubject(Provider.GOOGLE, "g-unverified")).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("victim@example.com")).thenReturn(false);

        assertThatThrownBy(() -> service().resolveOrCreate(
                new VerifiedIdentity(Provider.GOOGLE, "g-unverified", "victim@example.com", false), Language.EN))
                .as("an account made on an address nobody proved would later swallow the real owner's code "
                        + "sign-in, with the provider sign-in still attached")
                .isInstanceOf(InvalidCredentialsException.class);
        verify(userRepository, never()).save(any());
        verify(identityRepository, never()).save(any());
    }

    @Test
    void resolveOrCreate_rejectsMissingEmailForNewIdentity() {
        when(identityRepository.findByProviderAndSubject(Provider.APPLE, "a-4")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().resolveOrCreate(
                new VerifiedIdentity(Provider.APPLE, "a-4", null, true), Language.EN))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
