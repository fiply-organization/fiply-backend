package com.typer.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Group name and the competitions it tracks.")
record SaveGroupRequest(
        @NotBlank(message = "name is required")
        @Size(max = 120, message = "name is at most 120 characters")
        String name,
        @Schema(description = "apiIds of tracked competitions; the list replaces whatever was there")
        List<Long> leagueApiIds
) {
}
