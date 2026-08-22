package com.typer.users.internal;

import com.typer.users.internal.identity.AuthTokens;

public record LoginResult(AuthTokens tokens, boolean newUser) {
}
