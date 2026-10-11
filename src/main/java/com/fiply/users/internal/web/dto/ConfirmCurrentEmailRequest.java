package com.fiply.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "The code sent to the address currently on the account. The address itself is not sent: "
        + "the server knows it, and accepting one from the client would let a caller nominate where to look.")
public record ConfirmCurrentEmailRequest(
        @Schema(description = "6-digit code from the email", example = "123456")
        @NotBlank(message = "code cannot be null")
        @Pattern(regexp = "\\d{6}", message = "code must be 6 digits")
        String code
) {
}
