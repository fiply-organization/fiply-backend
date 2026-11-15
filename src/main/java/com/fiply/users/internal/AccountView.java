package com.fiply.users.internal;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;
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
        @Schema(description = "When the nickname may be changed again, null while a change is allowed now. A "
                + "nickname can be changed once every 30 days. Changes made during onboarding do not start "
                + "the clock: replacing the generated nickname never does, and neither do corrections while "
                + "the account is under 24 hours old and has no avatar yet")
        @Nullable OffsetDateTime loginChangeableFrom,
        @Schema(description = "Email the account signs in with", example = "patryk@example.com") String email,
        @Schema(description = "Every way this account can sign in, each one of EMAIL, APPLE and GOOGLE. A player "
                + "who signed up by email and later used a provider with the same verified address has both, "
                + "which is why this is a list and not a single method", example = "[\"EMAIL\"]")
        @ArraySchema(schema = @Schema(types = "string", allowableValues = {"EMAIL", "APPLE", "GOOGLE"}))
        List<String> loginMethods,
        @Schema(description = "Whether the address can be changed here. False for an account that signs in "
                + "only through Apple or Google: there the provider owns the address, and rewriting ours "
                + "would leave the two disagreeing at the next sign-in. Render the row greyed out with the "
                + "provider from loginMethods rather than offering a button that cannot work")
        boolean emailChangeable,
        @Schema(description = "Avatar, null until the player picks one") @Nullable Avatar avatar,
        @Schema(description = "Language the sign-in emails are written in", example = "EN") String language,
        @Schema(description = "When the account was created") OffsetDateTime createdAt
) {
}
