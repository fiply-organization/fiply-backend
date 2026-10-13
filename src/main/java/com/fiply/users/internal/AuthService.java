package com.fiply.users.internal;

import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.EmailCodeService;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.social.SocialVerifiers;
import com.fiply.users.internal.identity.token.TokenService;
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

    public LoginResult loginWithSocial(Provider provider, String idToken, Language languageOfNewcomer) {
        return issue(socialVerifiers.verify(provider, idToken), languageOfNewcomer);
    }

    public void startEmailCode(String email, Language languageOfNewcomer) {
        emailCodeService.start(email, languageOfNewcomer);
    }

    public LoginResult verifyEmailCode(String email, String code, Language languageOfNewcomer) {
        return issue(emailCodeService.verify(email, code), languageOfNewcomer);
    }

    public AuthTokens refresh(String refreshToken) {
        return tokenService.refresh(refreshToken);
    }

    public void logout(String refreshToken) {
        tokenService.revoke(refreshToken);
    }

    private LoginResult issue(VerifiedIdentity identity, Language languageOfNewcomer) {
        ResolvedAccount account = resolveOnceMoreIfSomebodyBeatUsToIt(identity, languageOfNewcomer);
        return new LoginResult(tokenService.issueFor(account.user()), account.created());
    }

    private ResolvedAccount resolveOnceMoreIfSomebodyBeatUsToIt(VerifiedIdentity identity,
                                                                Language languageOfNewcomer) {
        try {
            return accountService.resolveOrCreate(identity, languageOfNewcomer);
        } catch (DataIntegrityViolationException e) {
            return accountService.resolveOrCreate(identity, languageOfNewcomer);
        }
    }
}
