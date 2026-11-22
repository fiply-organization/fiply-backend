package com.fiply.petitions.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@Schema(description = "A signature on a petition. It counts only after the link from the confirmation email is used.")
record SignRequest(
        @Schema(description = "The petition", example = "lewandowski-2020")
        @NotBlank(message = "petition cannot be null")
        String petition,

        @Schema(description = "The signer's first name. With the country and the city it is all that goes out "
                + "with the petition", example = "Karol")
        @NotBlank(message = "name cannot be null")
        @Size(max = 50, message = "name must be at most 50 characters")
        String name,

        @Schema(description = "ISO 3166-1 alpha-2 country code", example = "PL")
        @NotBlank(message = "country cannot be null")
        @Pattern(regexp = "[A-Za-z]{2}", message = "country must be a two-letter code")
        String country,

        @Schema(description = "Optional city", example = "Kraków")
        @Size(max = 80, message = "city must be at most 80 characters")
        String city,

        @Schema(description = "Address the confirmation email goes to; it never leaves Fiply",
                example = "jan@example.com")
        @NotBlank(message = "email cannot be null")
        @Email(message = "invalid email")
        @Size(max = 320, message = "email must be at most 320 characters")
        String email,

        @Schema(description = "Language of the page the signature came from, and of the emails that follow",
                example = "pl", allowableValues = {"pl", "en"})
        @NotBlank(message = "language cannot be null")
        @Pattern(regexp = "(?i)pl|en", message = "language must be pl or en")
        String language,

        @Schema(description = "The required checkbox: the signer signs the petition and agrees that their name, "
                + "country and city are delivered with it. Must be true")
        @NotNull(message = "signed cannot be null")
        @AssertTrue(message = "signed must be true")
        Boolean signed,

        @Schema(description = "The optional, separate checkbox: emails from Fiply about news and the app launch")
        boolean marketingConsent,

        @Schema(description = "Token from the Cloudflare Turnstile widget on the page. Required once the server "
                + "has a Turnstile secret; until then it is ignored")
        @Nullable
        @Size(max = 2048, message = "captchaToken must be at most 2048 characters")
        String captchaToken
) {
}
