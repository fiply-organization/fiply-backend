package com.typer.users.internal.identity.social;

import com.typer.users.internal.identity.Provider;
import com.typer.users.internal.identity.VerifiedIdentity;

interface SocialIdentityVerifier {

    Provider provider();

    VerifiedIdentity verify(String idToken);
}
