package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.ReportService;
import com.fiply.moderation.internal.ReportView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only, granted by hand in the database.")
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
class AdminReportController {

    private final ReportService reportService;

    @Operation(summary = "Latest player reports",
            description = "Newest first. Reports by or about a deleted account are gone with it.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping
    List<ReportView> reports(
            @Parameter(description = "How many to return, 1..500") @RequestParam(defaultValue = "100") int limit) {
        return reportService.recent(limit);
    }
}
