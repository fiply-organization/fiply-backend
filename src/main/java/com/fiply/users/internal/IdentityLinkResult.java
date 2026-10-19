package com.fiply.users.internal;

import com.fiply.users.internal.identity.AuthTokens;

public record IdentityLinkResult(AccountView account, AuthTokens switchedTo) {
}
