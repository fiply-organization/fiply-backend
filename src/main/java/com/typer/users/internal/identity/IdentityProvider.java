package com.typer.users.internal.identity;

public interface IdentityProvider {

    String createUser(NewIdentity identity);

    AuthTokens authenticate(String usernameOrEmail, String password);

    AuthTokens refresh(String refreshToken);

    void deleteUser(String externalId);
}
