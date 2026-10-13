package com.fiply.users.internal;

import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.EmailCodeService;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.social.SocialVerifiers;
import com.fiply.users.internal.identity.token.TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final VerifiedIdentity IDENTITY =
            new VerifiedIdentity(Provider.GOOGLE, "g-1", "jan@example.com", true);

    @Mock
    SocialVerifiers socialVerifiers;
    @Mock
    EmailCodeService emailCodeService;
    @Mock
    AccountService accountService;
    @Mock
    TokenService tokenService;

    private AuthService service() {
        return new AuthService(socialVerifiers, emailCodeService, accountService, tokenService);
    }

    private static AuthTokens tokens() {
        return new AuthTokens("access", "refresh", 900, 2592000, "Bearer");
    }

    @Test
    void twoFirstTimeSignInsAtOnce_theSecondOneFindsTheAccountTheFirstCreated() {
        User winner = User.provision("jan", "jan@example.com", Language.EN);
        when(socialVerifiers.verify(Provider.GOOGLE, "id-token")).thenReturn(IDENTITY);
        when(accountService.resolveOrCreate(IDENTITY, Language.EN))
                .thenThrow(new DataIntegrityViolationException("uq_user_identities_provider_subject"))
                .thenReturn(new ResolvedAccount(winner, false));
        when(tokenService.issueFor(winner)).thenReturn(tokens());

        LoginResult result = service().loginWithSocial(Provider.GOOGLE, "id-token", Language.EN);

        assertThat(result.tokens().accessToken()).isEqualTo("access");
        assertThat(result.newUser())
                .as("the account existed by the time we looked again, so this is not onboarding")
                .isFalse();
        verify(accountService, times(2)).resolveOrCreate(IDENTITY, Language.EN);
    }

    @Test
    void aConflictThatSurvivesTheSecondAttemptIsNotSwallowed() {
        when(socialVerifiers.verify(Provider.GOOGLE, "id-token")).thenReturn(IDENTITY);
        when(accountService.resolveOrCreate(IDENTITY, Language.EN))
                .thenThrow(new DataIntegrityViolationException("something else entirely"));

        assertThatThrownBy(() -> service().loginWithSocial(Provider.GOOGLE, "id-token", Language.EN))
                .as("retrying forever would hide a real constraint problem")
                .isInstanceOf(DataIntegrityViolationException.class);

        verify(accountService, times(2)).resolveOrCreate(IDENTITY, Language.EN);
    }

    @Test
    void theEmailCodePathGetsTheSameSecondChance() {
        User winner = User.provision("jan", "jan@example.com", Language.EN);
        when(emailCodeService.verify("jan@example.com", "123456")).thenReturn(IDENTITY);
        when(accountService.resolveOrCreate(IDENTITY, Language.EN))
                .thenThrow(new DataIntegrityViolationException("uq_user_identities_provider_subject"))
                .thenReturn(new ResolvedAccount(winner, true));
        when(tokenService.issueFor(winner)).thenReturn(tokens());

        assertThat(service().verifyEmailCode("jan@example.com", "123456", Language.EN).newUser()).isTrue();
    }
}
