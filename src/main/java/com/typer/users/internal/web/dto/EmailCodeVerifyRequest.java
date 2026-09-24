package com.typer.users.internal.web.dto;

import com.typer.users.internal.identity.EmailAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "Exchange an emailed 6-digit code for tokens.")
public record EmailCodeVerifyRequest(
        @Schema(description = "Email the code was sent to", example = "jan@example.com")
        @NotBlank(message = "email cannot be null")
        @Email(message = "invalid email")
        String email,

        @Schema(description = "6-digit code from the email", example = "123456")
        @NotBlank(message = "code cannot be null")
        @Pattern(regexp = "\\d{6}", message = "code must be 6 digits")
        String code
) {

    public EmailCodeVerifyRequest {
        email = EmailAddress.normalize(email);
    }
}
