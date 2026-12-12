package com.fiply.audit.internal.web;

import com.fiply.audit.internal.AdminActionLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminAuditController {

    private final AdminActionLog actionLog;

    @Operation(summary = "What admins did",
            description = "Every change made in the back office, newest first: suspensions, renames, address "
                    + "changes, deletions, role changes, group limits and owners, result overrides, warnings, "
                    + "announcements and the season-picks unlock. Reads are not logged. An action shows up here a "
                    + "moment after it happened, once its transaction is committed.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/audit")
    AdminActionLog.Page actions(
            @Parameter(description = "Only actions on this kind of thing: USER, GROUP, FIXTURE, REPORT or SETTING")
            @RequestParam(required = false) String targetType,
            @Parameter(description = "Only actions on this account id, group id, fixture apiId or setting name")
            @RequestParam(required = false) String targetId,
            @Parameter(description = "Only actions of this admin") @RequestParam(required = false) UUID adminId,
            @Parameter(description = "How many to skip") @RequestParam(defaultValue = "0") int offset,
            @Parameter(description = "How many to return, 1..200") @RequestParam(defaultValue = "50") int limit) {
        return actionLog.search(targetType, targetId, adminId, offset, limit);
    }
}
