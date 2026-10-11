package com.fiply.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;

@Schema(description = "Confirm deleting the account. The word typed on the screen is a guard in the app; "
        + "the API takes an explicit flag so a stray request cannot wipe an account.")
public record DeleteAccountRequest(
        @Schema(description = "Must be true", example = "true")
        @AssertTrue(message = "confirm must be true")
        boolean confirm
) {
}
