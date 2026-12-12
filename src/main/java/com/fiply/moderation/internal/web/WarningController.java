package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.WarningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Moderation", description = "Reporting players to moderation.")
@RestController
@RequestMapping("/api/me/warnings")
@RequiredArgsConstructor
class WarningController {

    private final WarningService warningService;

    @Operation(summary = "My warnings",
            description = "Warnings admins gave me, newest first. One with acknowledgedAt null has not been "
                    + "confirmed yet: show it until the player confirms, then POST its acknowledgement. A further "
                    + "breach can end in a suspension.")
    @GetMapping
    List<WarningService.WarningView> warnings() {
        return warningService.myWarnings();
    }

    @Operation(summary = "Confirm I read a warning",
            description = "Idempotent: confirming again keeps the first time.")
    @ApiResponse(responseCode = "404", description = "No such warning for this player")
    @PostMapping("/{warningId}/acknowledgement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void acknowledge(@Parameter(description = "Warning id") @PathVariable UUID warningId) {
        warningService.acknowledge(warningId);
    }
}
