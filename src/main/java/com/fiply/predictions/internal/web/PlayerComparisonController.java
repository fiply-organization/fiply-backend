package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.PlayerComparison;
import com.fiply.predictions.internal.PlayerComparisonService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Predictions", description = "Comparing yourself to somebody you play with.")
@RestController
@RequestMapping("/api/me/compare")
@RequiredArgsConstructor
class PlayerComparisonController {

    private final PlayerComparisonService comparisonService;

    @Operation(summary = "Compare lifetime numbers with another player",
            description = "Bets placed, accuracy and points, for you and for them. Only somebody you share "
                    + "a group with can be compared, and asking about anybody else answers 404 rather than "
                    + "admitting they exist.")
    @ApiResponse(responseCode = "404", description = "Not somebody you share a group with")
    @GetMapping("/{userId}")
    PlayerComparison compare(@Parameter(description = "The other player") @PathVariable UUID userId) {
        return comparisonService.compare(userId);
    }
}
