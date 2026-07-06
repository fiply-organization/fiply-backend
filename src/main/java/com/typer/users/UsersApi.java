package com.typer.users;

public interface UsersApi {

    UserView getOrProvision(String externalId, String login, String email);
}
