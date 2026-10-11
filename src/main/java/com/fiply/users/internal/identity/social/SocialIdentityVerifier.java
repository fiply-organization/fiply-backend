package com.fiply.users.internal.identity.social;

import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;

interface SocialIdentityVerifier {

    Provider provider();

    VerifiedIdentity verify(String idToken);
}
