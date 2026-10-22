package com.fiply.users.internal.web.dto;

import com.fiply.users.internal.AccountToKeep;
import com.fiply.users.internal.identity.Provider;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "An Apple or Google sign-in to add to the signed-in account.")
public record LinkIdentityRequest(
        @Schema(description = "Identity provider to add", example = "APPLE", allowableValues = {"GOOGLE", "APPLE"})
        @NotNull(message = "provider cannot be null")
        Provider provider,

        @Schema(description = "id_token (JWT) returned by the provider SDK",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "idToken cannot be null")
        String idToken,

        @Schema(description = "Only matters when this sign-in already has an account of its own. CURRENT keeps "
                + "the signed-in account and deletes the other, OTHER does the reverse. Leave it out to let the "
                + "server keep whichever account has predictions or groups; when both have them the answer is "
                + "409 BOTH_ACCOUNTS_IN_USE and the player has to choose", nullable = true)
        AccountToKeep keep
) {
}
