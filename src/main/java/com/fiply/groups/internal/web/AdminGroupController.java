package com.fiply.groups.internal.web;

import com.fiply.shared.StatsGrain;
import com.fiply.groups.internal.AdminGroupFilter;
import com.fiply.groups.internal.AdminGroupPage;
import com.fiply.groups.internal.AdminGroupSeries;
import com.fiply.groups.internal.AdminGroupSeriesService;
import com.fiply.groups.internal.AdminGroupService;
import com.fiply.groups.internal.AdminGroupSort;
import com.fiply.groups.internal.AdminGroupStats;
import com.fiply.groups.internal.AdminGroupView;
import com.fiply.groups.internal.AdminInvitationSeries;
import com.fiply.groups.internal.AdminInvitationSeriesService;
import com.fiply.groups.internal.GroupCommandService;
import com.fiply.groups.internal.GroupQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
class AdminGroupController {

    private final AdminGroupService adminGroupService;
    private final AdminGroupSeriesService adminGroupSeriesService;
    private final AdminInvitationSeriesService adminInvitationSeriesService;
    private final GroupQueryService queryService;
    private final GroupCommandService commandService;

    @Operation(summary = "Search groups",
            description = "Newest first unless sorted otherwise. The query matches part of the name, case aside, a "
                    + "whole invite code or a whole group id; memberId keeps only the groups that player is in. "
                    + "Filters add up.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A filter, the sort or the direction has a wrong value"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/groups")
    AdminGroupPage groups(
            @Parameter(description = "Part of a name, an invite code or a group id")
            @RequestParam(required = false) String query,
            @Parameter(description = "Only the groups this account is in") @RequestParam(required = false)
            UUID memberId,
            @Parameter(description = "Only groups playing this competition now, by its apiId", example = "39")
            @RequestParam(required = false) Long leagueApiId,
            @Parameter(description = "Only groups with at least this many members")
            @RequestParam(required = false) Integer minMembers,
            @Parameter(description = "Only groups with at most this many members; 1 finds the lonely ones")
            @RequestParam(required = false) Integer maxMembers,
            @Parameter(description = "true: only groups with a competition in play; false: only groups without one")
            @RequestParam(required = false) Boolean playing,
            @Parameter(description = "What to order by") @RequestParam(defaultValue = "CREATED") AdminGroupSort sort,
            @Parameter(description = "ASC or DESC; without it NAME goes from A, the others from the newest or "
                    + "the biggest") @RequestParam(required = false) Sort.Direction direction,
            @Parameter(description = "How many to skip") @RequestParam(defaultValue = "0") int offset,
            @Parameter(description = "How many to return, 1..200") @RequestParam(defaultValue = "50") int limit) {
        return adminGroupService.search(new AdminGroupFilter(query, memberId, leagueApiId, minMembers, maxMembers,
                playing, sort, direction), offset, limit);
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

    @Operation(summary = "Rename a group and set its competitions",
            description = "The owner's PUT /api/groups/{groupId} without its guards: the member and competition "
                    + "limits do not apply, and a competition being played can be dropped, its standing in the "
                    + "group going with it. Finished seasons always stay. Omitting the list leaves it untouched.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing name"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group"),
            @ApiResponse(responseCode = "409", description = "A competition whose season the group already played to "
                    + "the end, while its next season is not out yet, \"reason\" is SEASON_FINISHED"),
            @ApiResponse(responseCode = "422", description = "A competition added has no current season to track")
    })
    @PutMapping("/groups/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@Parameter(description = "Group id") @PathVariable UUID groupId,
                @Valid @RequestBody SaveGroupRequest request) {
        commandService.adminUpdate(groupId, request.name(), request.leagueApiIds());
    }

    @Operation(summary = "Delete a group",
            description = "With its members, its seasons and their frozen standings. Cannot be undone.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group")
    })
    @DeleteMapping("/groups/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        commandService.adminDelete(groupId);
    }

    @Operation(summary = "Put a player into a group",
            description = "As if they joined with the code, the member limit aside: the owner gets the usual "
                    + "push, the player gets nothing. Adding somebody already in the group changes nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group"),
            @ApiResponse(responseCode = "409", description = "The player has not chosen a nickname yet; "
                    + "\"reason\" is NICKNAME_REQUIRED"),
            @ApiResponse(responseCode = "422", description = "No such player")
    })
    @PutMapping("/groups/{groupId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void addMember(@Parameter(description = "Group id") @PathVariable UUID groupId,
                   @Parameter(description = "Account id") @PathVariable UUID userId) {
        commandService.adminAddMember(groupId, userId);
    }

    @Operation(summary = "Take a player out of a group",
            description = "Also while a competition is being played, which the owner cannot do. The invite code "
                    + "is rotated, so the old one stops letting them back. Removing the owner passes the group "
                    + "to the longest-standing member; removing the last player deletes the group.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group"),
            @ApiResponse(responseCode = "422", description = "The player is not in this group")
    })
    @DeleteMapping("/groups/{groupId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@Parameter(description = "Group id") @PathVariable UUID groupId,
                      @Parameter(description = "Account id") @PathVariable UUID userId) {
        commandService.adminRemoveMember(groupId, userId);
    }

    @Operation(summary = "Set a group's own limits",
            description = "Overrides the standard member and competition limits for this group alone; a null "
                    + "field puts the standard one back. A limit below what the group already has removes "
                    + "nobody and drops nothing: it only stops the group from growing, as the standard limits do. "
                    + "Every player-facing view of the group reports the limit in force.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A limit below 1 or above its ceiling"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group")
    })
    @PutMapping("/groups/{groupId}/limits")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setLimits(@Parameter(description = "Group id") @PathVariable UUID groupId,
                   @Valid @RequestBody AdminGroupLimitsRequest request) {
        commandService.adminSetLimits(groupId, request.memberLimit(), request.competitionLimit());
    }

    @Operation(summary = "Make a member the group's owner",
            description = "The owner's hand-over without the owner: the current owner stays in the group as a "
                    + "member. Naming the current owner changes nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "userId is missing"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group"),
            @ApiResponse(responseCode = "422", description = "The player is not in this group")
    })
    @PutMapping("/groups/{groupId}/owner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void handOver(@Parameter(description = "Group id") @PathVariable UUID groupId,
                  @Valid @RequestBody HandOverRequest request) {
        commandService.adminHandOver(groupId, request.userId());
    }

    @Operation(summary = "Give a group a new invite code",
            description = "The old code stops working at once; members stay. For a code that leaked.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group")
    })
    @PostMapping("/groups/{groupId}/invite-code")
    InviteCodeView rotateInviteCode(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        return new InviteCodeView(commandService.adminRotateInviteCode(groupId));
    }

    @Schema(name = "AdminGroupAnnouncementRequest", description = "A push from the team to one group's members.")
    record AnnouncementRequest(
            @Schema(description = "Push title, 1-60 characters") @NotBlank(message = "title is required")
            @Size(max = 60, message = "title is at most 60 characters") String title,
            @Schema(description = "Push body, 1-240 characters") @NotBlank(message = "body is required")
            @Size(max = 240, message = "body is at most 240 characters") String body
    ) {
    }

    @Schema(name = "AdminGroupAnnouncementResult", description = "How many members the push was addressed to.")
    record AnnouncementResult(@Schema(description = "Members of the group; only those whose app build knows "
            + "announcement texts (pushTexts 4 or more) actually see it") int members) {
    }

    @Operation(summary = "Send a push to a group's members",
            description = "Like POST /api/admin/announcements, but only to the members of this group.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing or too long title or body"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such group")
    })
    @PostMapping("/groups/{groupId}/announcement")
    AnnouncementResult announce(@Parameter(description = "Group id") @PathVariable UUID groupId,
                                @Valid @RequestBody AnnouncementRequest request) {
        return new AnnouncementResult(adminGroupService.announce(groupId, request.title(), request.body()));
    }

    @Operation(summary = "Groups in numbers")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/stats/groups")
    AdminGroupStats stats() {
        return adminGroupService.stats();
    }

    @Operation(summary = "Groups over a range of days",
            description = "Groups created and players joining per day between from and to, both included, counted "
                    + "in the site's display zone, and how big the groups are today. Without from the range is the "
                    + "last 30 days; to never lies past today, and a range longer than 731 days keeps its last 731.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A date is not YYYY-MM-DD or grain is not DAY or HOUR"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/stats/groups/series")
    AdminGroupSeries series(
            @Parameter(description = "First day", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "DAY or HOUR; HOUR splits a range of up to seven days into hours and "
                    + "falls back to DAY for a longer one", example = "HOUR")
            @RequestParam(defaultValue = "DAY") StatsGrain grain) {
        return adminGroupSeriesService.series(from, to, grain);
    }

    @Operation(summary = "Invitations over a range of days",
            description = "Invitations sent, accepted, declined and withdrawn, and players who came with a group's "
                    + "code, per day between from and to, both included. Only counts are kept, never who invited "
                    + "whom. Without from the range is the last 30 days; to never lies past today, and a range "
                    + "longer than 731 days keeps its last 731.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A date is not YYYY-MM-DD or grain is not DAY or HOUR"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/stats/invitations/series")
    AdminInvitationSeries invitations(
            @Parameter(description = "First day", example = "2027-01-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day", example = "2027-01-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "DAY or HOUR; HOUR splits a range of up to seven days into hours and "
                    + "falls back to DAY for a longer one", example = "HOUR")
            @RequestParam(defaultValue = "DAY") StatsGrain grain) {
        return adminInvitationSeriesService.series(from, to, grain);
    }
}
