package com.fiply.users.internal;

import com.fiply.users.internal.identity.AuthTokens;

public record LoginResult(AuthTokens tokens, boolean newUser) {
}
