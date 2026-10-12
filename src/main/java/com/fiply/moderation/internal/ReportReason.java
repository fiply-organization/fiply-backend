package com.fiply.moderation.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Why the player is reported, one of the closed list the app offers: SPAM \"Spam\", "
        + "OFFENSIVE_NAME_OR_AVATAR \"Obraźliwa nazwa lub avatar\", HARASSMENT \"Nękanie innych graczy\", "
        + "IMPERSONATION \"Podszywanie się pod inną osobę\", OTHER \"Coś innego\"")
public enum ReportReason {
    SPAM,
    OFFENSIVE_NAME_OR_AVATAR,
    HARASSMENT,
    IMPERSONATION,
    OTHER
}
