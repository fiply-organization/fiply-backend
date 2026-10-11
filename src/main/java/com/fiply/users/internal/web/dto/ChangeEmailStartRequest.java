package com.fiply.users.internal.web.dto;

import com.fiply.users.internal.identity.EmailAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Ask for a 6-digit code confirming a new email address.")
public record ChangeEmailStartRequest(
        @Schema(description = "The new address; the code is sent there, not to the current one",
                example = "patryk@example.com")
        @NotBlank(message = "email cannot be null")
        @Email(message = "invalid email")
        String email
) {

    public ChangeEmailStartRequest {
        email = EmailAddress.normalize(email);
    }
}
