package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.WarningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin/users/{userId}/warnings")
@RequiredArgsConstructor
class AdminWarningController {

    private final WarningService warningService;

    @Schema(name = "AdminWarningRequest", description = "What the player is told.")
    record WarnRequest(
            @Schema(description = "Shown to the player as written, 1-500 characters",
                    example = "Twój nick łamie regulamin. Kolejne naruszenie skończy się blokadą konta.")
            @NotBlank(message = "message is required")
            @Size(max = 500, message = "message is at most 500 characters")
            String message,
            @Schema(description = "The report this answers; optional") @Nullable UUID reportId
    ) {
    }

    @Operation(summary = "Warn a player",
            description = "The player sees it in GET /api/me/warnings until they confirm it. No push and no "
                    + "e-mail go out. For a harder step, suspend the account, also for a set time.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Warning given"),
            @ApiResponse(responseCode = "400", description = "Missing or too long message"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such active player")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    WarningService.WarningView warn(@Parameter(description = "Account id") @PathVariable UUID userId,
                                    @Valid @RequestBody WarnRequest request) {
        return warningService.warn(userId, request.message(), request.reportId());
    }

    @Operation(summary = "A player's warnings", description = "Newest first, with whether each was confirmed.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping
    List<WarningService.WarningView> warnings(@Parameter(description = "Account id") @PathVariable UUID userId) {
        return warningService.warningsOf(userId);
    }
}
