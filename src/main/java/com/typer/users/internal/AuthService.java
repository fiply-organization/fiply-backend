package com.typer.users.internal;

import com.typer.users.internal.domain.User;
import com.typer.users.internal.identity.AuthTokens;
import com.typer.users.internal.identity.MagicLinkService;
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
    private final MagicLinkService magicLinkService;
    private final AccountService accountService;
    private final TokenService tokenService;

    public AuthTokens loginWithSocial(Provider provider, String idToken) {
        VerifiedIdentity identity = socialVerifiers.verify(provider, idToken);
        User user = accountService.resolveOrCreate(identity);
        return tokenService.issueFor(user);
    }

    public void startMagicLink(String email) {
        magicLinkService.start(email);
    }

    public AuthTokens verifyMagicLink(String token) {
        VerifiedIdentity identity = magicLinkService.verify(token);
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
