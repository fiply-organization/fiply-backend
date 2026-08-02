package com.typer.users.internal.identity;

public record VerifiedIdentity(Provider provider, String subject, String email, boolean emailVerified) {
}
