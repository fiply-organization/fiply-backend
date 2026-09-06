package com.typer.users.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "The signed-in player's own account, as shown on the \"Your account\" screen.")
public record AccountView(
        @Schema(description = "Player id, the same value as the \"sub\" claim") UUID id,
        @Schema(description = "Public nickname, shown in rankings", example = "patryk") String login,
        @Schema(description = "True while the nickname is still the one we generated from the email address, "
                + "so onboarding can offer to change it. Stays true until the player saves a nickname of "
                + "their own, which makes it survive a reinstall and a second device in a way the newUser "
                + "flag on a token cannot")
        boolean loginGenerated,
        @Schema(description = "Email the account signs in with", example = "patryk@example.com") String email,
        @Schema(description = "Avatar, null until the player picks one") String avatarUrl,
        @Schema(description = "Language the sign-in emails are written in", example = "EN") String language,
        @Schema(description = "When the account was created") OffsetDateTime createdAt
) {
}
