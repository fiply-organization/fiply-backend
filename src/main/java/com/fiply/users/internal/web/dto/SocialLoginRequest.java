package com.fiply.users.internal.web.dto;

import com.fiply.users.internal.identity.Provider;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Social login payload: an id_token obtained natively from Apple or Google.")
public record SocialLoginRequest(
        @Schema(description = "Identity provider. Email sign-in has its own code endpoints", example = "GOOGLE",
                allowableValues = {"GOOGLE", "APPLE"})
        @NotNull(message = "provider cannot be null")
        Provider provider,

        @Schema(description = "id_token (JWT) returned by the provider SDK",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "idToken cannot be null")
        String idToken
) {
}
