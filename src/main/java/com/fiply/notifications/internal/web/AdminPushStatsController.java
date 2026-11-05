package com.fiply.notifications.internal.web;

import com.fiply.notifications.internal.AdminPushStats;
import com.fiply.notifications.internal.AdminPushStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only, granted by hand in the database.")
@RestController
@RequiredArgsConstructor
class AdminPushStatsController {

    private final AdminPushStatsService statsService;

    @Operation(summary = "Push devices and deliveries in numbers")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/stats/push")
    AdminPushStats stats() {
        return statsService.stats();
    }
}
