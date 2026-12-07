package com.fiply.users.internal.identity.exception;

public class AccountDeletedException extends InvalidCredentialsException {

    public AccountDeletedException() {
        super("The account is deleted");
    }
}
