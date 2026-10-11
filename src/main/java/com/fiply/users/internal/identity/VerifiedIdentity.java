package com.fiply.users.internal.identity;

public record VerifiedIdentity(Provider provider, String subject, String email, boolean emailVerified) {

    public VerifiedIdentity {
        email = EmailAddress.normalize(email);
        if (provider == Provider.EMAIL) {
            subject = EmailAddress.normalize(subject);
        }
    }
}
