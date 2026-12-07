package com.fiply.users.internal.identity.token;

import com.fiply.users.internal.AccountSuspendedException;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.exception.AccountDeletedException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TokenService {

    private static final String BEARER = "Bearer";

    private final TokenIssuer tokenIssuer;
    private final RefreshTokenService refreshTokenService;
    private final AuthProperties properties;
    private final UserRepository userRepository;

    public AuthTokens issueFor(User user) {
        requireUsable(user);
        RefreshTokenService.Issued refresh = refreshTokenService.issue(user.getId());
        return toAuthTokens(tokenIssuer.issueAccessToken(user, refresh.id()), refresh.raw());
    }

    public AuthTokens refresh(String refreshToken) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(refreshToken);
        User user = userRepository.findById(rotation.userId())
                .orElseThrow(() -> new InvalidCredentialsException("Unknown user"));
        requireUsable(user);
        String access = tokenIssuer.issueAccessToken(user, rotation.sessionId());
        return toAuthTokens(access, rotation.refreshToken());
    }

    public void revoke(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    private static void requireUsable(User user) {
        if (user.isSuspended()) {
            throw new AccountSuspendedException(user.getId());
        }
        if (user.isDeleted()) {
            throw new AccountDeletedException();
        }
    }

    private AuthTokens toAuthTokens(String access, String refresh) {
        return new AuthTokens(
                access,
                refresh,
                properties.accessTtl().toSeconds(),
                properties.refreshTtl().toSeconds(),
                BEARER);
    }
}
