package com.typer.users.internal;

import com.typer.users.internal.domain.User;
import com.typer.users.internal.identity.AuthTokens;
import com.typer.users.internal.identity.EmailCodeService;
import com.typer.users.internal.identity.Provider;
import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.social.SocialVerifiers;
import com.typer.users.internal.identity.token.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SocialVerifiers socialVerifiers;
    private final EmailCodeService emailCodeService;
    private final AccountService accountService;
    private final TokenService tokenService;

    public AuthTokens loginWithSocial(Provider provider, String idToken) {
        VerifiedIdentity identity = socialVerifiers.verify(provider, idToken);
        User user = accountService.resolveOrCreate(identity);
        return tokenService.issueFor(user);
    }

    public void startEmailCode(String email) {
        emailCodeService.start(email);
    }

    public AuthTokens verifyEmailCode(String email, String code) {
        VerifiedIdentity identity = emailCodeService.verify(email, code);
        User user = accountService.resolveOrCreate(identity);
        return tokenService.issueFor(user);
    }

    public AuthTokens refresh(String refreshToken) {
        return tokenService.refresh(refreshToken);
    }

    public void logout(String refreshToken) {
        tokenService.revoke(refreshToken);
    }
}
