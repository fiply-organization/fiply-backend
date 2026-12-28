package com.fiply.predictions.internal.web;

import com.fiply.shared.StatsGrain;
import com.fiply.predictions.internal.AdminActivationFunnel;
import com.fiply.predictions.internal.AdminActivationFunnelService;
import com.fiply.predictions.internal.AdminPredictionSeries;
import com.fiply.predictions.internal.AdminPredictionSeriesService;
import com.fiply.predictions.internal.AdminPredictionStats;
import com.fiply.predictions.internal.AdminPredictionStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminPredictionStatsController {

    private final AdminPredictionStatsService statsService;
    private final AdminPredictionSeriesService seriesService;
    private final AdminActivationFunnelService activationFunnelService;

    @Operation(summary = "Predictions and settlement in numbers",
            description = "Bets still unsettled three hours after kickoff point at a sync or settlement problem.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/stats/predictions")
    AdminPredictionStats stats() {
        return statsService.stats();
    }

    @Operation(summary = "Predictions over a range of days",
            description = "Bets placed, players, newcomers, settlements and points per day between from and to, "
                    + "both included, counted in the site's display zone, with the range split by bet type, "
                    + "outcome, competition, hour, weekday and time before kickoff, and its top players and "
                    + "matches. Without from the range is the last 30 days; to never lies past today, and a range "
                    + "longer than 731 days keeps its last 731.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A date is not YYYY-MM-DD or grain is not DAY or HOUR"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/api/admin/stats/predictions/series")
    AdminPredictionSeries series(
            @Parameter(description = "First day", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "DAY or HOUR; HOUR splits a range of up to seven days into hours and "
                    + "falls back to DAY for a longer one", example = "HOUR")
            @RequestParam(defaultValue = "DAY") StatsGrain grain) {
        return seriesService.series(from, to, grain);
    }

    @Operation(summary = "Activation funnel of new accounts",
            description = "Of the accounts created between from and to, both included, how many placed a prediction, "
                    + "are in a group (their own counts) and invited somebody to one. Every number is about the same "
                    + "accounts, and what they did counts whenever they did it, also after the range. Inviting means "
                    + "sending an invitation in the app or sharing a personal link that another signed-in player "
                    + "opened; a link nobody opened and a bare code are not seen. Somebody who has left all "
                    + "their groups does not count as in one. Deleted and demo accounts are left out. Without from "
                    + "the range is the last 30 days; to never lies past today, and a range longer than 731 days "
                    + "keeps its last 731.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A date is not YYYY-MM-DD"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/api/admin/stats/activation")
    AdminActivationFunnel activation(
            @Parameter(description = "First day", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return activationFunnelService.funnel(from, to);
    }
}
