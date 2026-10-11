package com.fiply.users.internal.web.dto;

import com.fiply.users.internal.identity.EmailAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request a 6-digit sign-in code by email.")
public record EmailCodeStartRequest(
        @Schema(description = "Email address to send the code to", example = "jan@example.com")
        @NotBlank(message = "email cannot be null")
        @Email(message = "invalid email")
        String email
) {

    public EmailCodeStartRequest {
        email = EmailAddress.normalize(email);
    }
}
