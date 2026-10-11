package com.typer.users.internal;

import com.typer.users.internal.domain.Language;
import com.typer.users.internal.identity.AuthTokens;
import com.typer.users.internal.identity.EmailCodeService;
import com.typer.users.internal.identity.Provider;
import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.social.SocialVerifiers;
import com.typer.users.internal.identity.token.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SocialVerifiers socialVerifiers;
    private final EmailCodeService emailCodeService;
    private final AccountService accountService;
    private final TokenService tokenService;

    public LoginResult loginWithSocial(Provider provider, String idToken) {
        return issue(socialVerifiers.verify(provider, idToken));
    }

    public void startEmailCode(String email, Language languageOfNewcomer) {
        emailCodeService.start(email, languageOfNewcomer);
    }

    public LoginResult verifyEmailCode(String email, String code) {
        return issue(emailCodeService.verify(email, code));
    }

    public AuthTokens refresh(String refreshToken) {
        return tokenService.refresh(refreshToken);
    }

    public void logout(String refreshToken) {
        tokenService.revoke(refreshToken);
    }

    private LoginResult issue(VerifiedIdentity identity) {
        ResolvedAccount account = resolveOnceMoreIfSomebodyBeatUsToIt(identity);
        return new LoginResult(tokenService.issueFor(account.user()), account.created());
    }

    private ResolvedAccount resolveOnceMoreIfSomebodyBeatUsToIt(VerifiedIdentity identity) {
        try {
            return accountService.resolveOrCreate(identity);
        } catch (DataIntegrityViolationException e) {
            return accountService.resolveOrCreate(identity);
        }
    }
}
