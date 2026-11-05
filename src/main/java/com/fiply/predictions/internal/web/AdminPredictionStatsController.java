package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.AdminPredictionStats;
import com.fiply.predictions.internal.AdminPredictionStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only, granted by hand in the database.")
@RestController
@RequiredArgsConstructor
class AdminPredictionStatsController {

    private final AdminPredictionStatsService statsService;

    @Operation(summary = "Predictions and settlement in numbers",
            description = "Bets still unsettled three hours after kickoff point at a sync or settlement problem.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/stats/predictions")
    AdminPredictionStats stats() {
        return statsService.stats();
    }
}
