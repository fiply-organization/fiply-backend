package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.ReportService;
import com.fiply.moderation.internal.ReportStatus;
import com.fiply.moderation.internal.ReportView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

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
            @Parameter(description = "OPEN (not closed yet), RESOLVED or ALL")
            @RequestParam(defaultValue = "ALL") ReportStatus status,
            @Parameter(description = "How many to return, 1..500") @RequestParam(defaultValue = "100") int limit) {
        return reportService.recent(status, limit);
    }

    @Operation(summary = "Close a report",
            description = "Marks it handled, with an optional note for other admins. Closing again replaces the "
                    + "note. The same player reporting the same thing again reopens it.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such report")
    })
    @PutMapping("/{reportId}/resolution")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resolve(@Parameter(description = "Report id") @PathVariable UUID reportId,
                 @Valid @RequestBody ResolveReportRequest request) {
        reportService.resolve(reportId, request.note());
    }

    @Operation(summary = "Reopen a report")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such report")
    })
    @DeleteMapping("/{reportId}/resolution")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reopen(@Parameter(description = "Report id") @PathVariable UUID reportId) {
        reportService.reopen(reportId);
    }

    @Schema(description = "How an admin closed a report.")
    record ResolveReportRequest(
            @Schema(description = "Optional note, at most 500 characters")
            @Size(max = 500, message = "note is at most 500 characters")
            String note
    ) {
    }
}
