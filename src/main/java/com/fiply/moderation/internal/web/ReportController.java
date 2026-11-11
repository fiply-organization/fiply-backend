package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Moderation", description = "Reporting players to moderation.")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
class ReportController {

    private final ReportService reportService;

    @Operation(summary = "Report a player",
            description = "Sends the player to moderation with one reason from the closed list. Any active player "
                    + "can be reported, a group in common is not needed. Each reason is kept on its own; reporting "
                    + "the same player again for the same reason only refreshes the time. The count of reports against "
                    + "a player counts distinct reporters, so it never grows from one person. The answer is the same "
                    + "either way.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Report received"),
            @ApiResponse(responseCode = "404", description = "No active player with that id"),
            @ApiResponse(responseCode = "422", description = "The player is the caller"),
            @ApiResponse(responseCode = "429", description = "The caller already reported 10 other players in the "
                    + "last 24 hours, \"reason\" is REPORT_LIMIT_REACHED; Retry-After carries the seconds until one "
                    + "more is allowed. Reporting a player again with another reason does not count against it")
    })
    @PostMapping("/{userId}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(@PathVariable UUID userId, @Valid @RequestBody ReportRequest request) {
        reportService.report(userId, request.reason());
    }
}
