package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "Change the public nickname.")
public record ChangeLoginRequest(
        @Schema(description = "The public display name, 3-20 characters. Letters of any alphabet, digits, "
                + "spaces, hyphens, dots and underscores, starting and ending with a letter, digit or "
                + "underscore. Names people actually have are allowed on purpose, so \"Pawel\" spelt with "
                + "an l-stroke and \"Anna-Maria\" both pass. A 400 means the characters are wrong, a 409 "
                + "means somebody already uses that name",
                example = "Anna-Maria")
        @NotBlank(message = "login cannot be null")
        @Pattern(regexp = "[\\p{L}\\p{N}_][\\p{L}\\p{N}_ .-]{1,18}[\\p{L}\\p{N}_]",
                message = "login must be 3-20 characters of letters, digits, spaces, hyphens, dots or "
                        + "underscores, starting and ending with a letter, digit or underscore")
        String login
) {
}
