package com.fiply.users.internal.web.dto;

import com.fiply.users.internal.AccountView;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "The account the player is left with after linking a sign-in.")
public record IdentityLinkResponse(
        @Schema(description = "The account that stays, with the linked sign-in in loginMethods")
        AccountView account,
        @Schema(description = "New tokens when the account that stays is not the one the request was signed in "
                + "as: the old session belonged to the deleted account and is already revoked, so the client "
                + "switches to these. Null when the signed-in account stays", nullable = true)
        @Nullable TokenResponse tokens
) {
}
