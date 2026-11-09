package com.fiply.users;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Embeddable
@Schema(description = "An avatar the app draws from its own catalogue of parts. Each field is the id of one "
        + "chosen part. The server keeps the ids as sent and does not check them against the catalogue, so "
        + "an id the app no longer knows should fall back to that part's default.")
public record Avatar(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Head shape", example = "head-2")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_head") String head,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Torso", example = "torso-1")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_torso") String torso,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Eyes", example = "eyes-1")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_eyes") String eyes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Nose", example = "nose-3")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_nose") String nose,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Mouth", example = "mouth-2")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_mouth") String mouth,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Brows, drawn in hairColor", example = "brows-1")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_brows") String brows,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Beard, drawn in hairColor; \"none\" for no beard", example = "none")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_beard") String beard,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Hair; \"none\" for no hair", example = "hair-9")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_hair") String hair,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Skin colour", example = "skin-3")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_skin") String skin,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Colour of hair, beard and brows", example = "hair-color-2")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_hair_color") String hairColor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Eye colour", example = "eye-color-3")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_eye_color") String eyeColor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Shirt", example = "shirt-4")
        @NotBlank @Size(max = Avatar.MAX_LENGTH) @Pattern(regexp = Avatar.PART_ID) @Column(name = "avatar_shirt") String shirt
) {

    public static final int MAX_LENGTH = 32;
    public static final String PART_ID = "[a-z0-9-]+";
}
