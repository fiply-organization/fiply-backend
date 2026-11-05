package com.fiply.groups.internal.web;

import com.fiply.groups.internal.AdminGroupPage;
import com.fiply.groups.internal.AdminGroupService;
import com.fiply.groups.internal.AdminGroupStats;
import com.fiply.groups.internal.AdminGroupView;
import com.fiply.groups.internal.GroupQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only, granted by hand in the database.")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
class AdminGroupController {

    private final AdminGroupService adminGroupService;
    private final GroupQueryService queryService;

    @Operation(summary = "Search groups",
            description = "Newest first. The query matches part of the name, case aside, a whole invite code "
                    + "or a whole group id; memberId keeps only the groups that player is in.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/groups")
    AdminGroupPage groups(
            @Parameter(description = "Part of a name, an invite code or a group id")
            @RequestParam(required = false) String query,
            @Parameter(description = "Only the groups this account is in") @RequestParam(required = false)
            UUID memberId,
            @Parameter(description = "How many to skip") @RequestParam(defaultValue = "0") int offset,
            @Parameter(description = "How many to return, 1..200") @RequestParam(defaultValue = "50") int limit) {
        return adminGroupService.search(query, memberId, offset, limit);
    }

    @Operation(summary = "One group", description = "Members, invite code and every season it tracks or tracked.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group")
    })
    @GetMapping("/groups/{groupId}")
    AdminGroupView group(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        return queryService.adminDetail(groupId);
    }

    @Operation(summary = "Groups in numbers")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/stats/groups")
    AdminGroupStats stats() {
        return adminGroupService.stats();
    }
}
