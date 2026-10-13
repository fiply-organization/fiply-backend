package com.fiply.football.internal.web;

import com.fiply.football.internal.sync.ReferenceSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only, granted by hand in the database.")
@RestController
@RequestMapping("/api/admin/sync")
@RequiredArgsConstructor
class AdminSyncController {

    private final ReferenceSyncService referenceSyncService;

    @Operation(summary = "Refresh every squad now",
            description = "Starts the nightly reference sync straight away: competitions, teams and the squad of "
                    + "every team, one provider request per team. It runs in the background and takes minutes, "
                    + "so the answer only says it started. When a reference sync is already running, nightly or "
                    + "asked for earlier, this one is skipped rather than run twice.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Refresh started in the background"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @PostMapping("/squads")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void refreshSquads() {
        referenceSyncService.refreshSquadsNow();
    }
}
