package com.typer.groups.internal.web;

import com.typer.groups.internal.ConflictRetry;
import com.typer.groups.internal.GroupCommandService;
import com.typer.groups.internal.GroupDetail;
import com.typer.groups.internal.GroupQueryService;
import com.typer.groups.internal.JoinOutcome;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Groups", description = "Creating groups, joining them and managing the one you own.")
@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
class GroupController {

    private final GroupCommandService commandService;
    private final GroupQueryService queryService;

    @Operation(summary = "Create a group",
            description = "The caller becomes its owner. Competitions are optional and can be changed later. "
                    + "Answers with the whole group, invite code included, so the app can show the code "
                    + "straight away without asking again.")
    @ApiResponse(responseCode = "400", description = "Missing name")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    GroupDetail create(@Valid @RequestBody SaveGroupRequest request) {
        return queryService.detail(commandService.createGroup(request.name(), request.leagueApiIds()));
    }

    @Operation(summary = "Group details",
            description = "Members and tracked competitions, readable only by the members themselves, so a "
                    + "group id on its own reveals nothing until you are in.")
    @ApiResponse(responseCode = "404", description = "No such group you belong to")
    @GetMapping("/{groupId}")
    GroupDetail detail(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        return queryService.detail(groupId);
    }

    @Operation(summary = "Rename a group and set the competitions it tracks",
            description = "Owner only. A competition list that is present replaces the tracked set wholesale, "
                    + "so send the full set; omitting the field leaves the competitions untouched.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing name"),
            @ApiResponse(responseCode = "403", description = "Only the owner may change a group"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @PutMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@Parameter(description = "Group id") @PathVariable UUID groupId,
                @Valid @RequestBody SaveGroupRequest request) {
        commandService.update(groupId, request.name(), request.leagueApiIds());
    }

    @Operation(summary = "How this group scores",
            description = "Members only. Returns the group's own numbers when it has them and the default "
                    + "ruleset when it does not, so the screen always has something to show.")
    @ApiResponse(responseCode = "404", description = "No such group you belong to")
    @GetMapping("/{groupId}/scoring-rules")
    GroupScoringRulesView scoringRules(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        return GroupScoringRulesView.from(queryService.scoringRules(groupId));
    }

    @Operation(summary = "Set what a hit is worth in this group",
            description = "Administrators only - a group owner cannot rewrite their own scoring. The whole set "
                    + "is replaced at once. Group standings are counted at read time, so new numbers apply to "
                    + "matches already settled as well. Global points and every other group are untouched.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A missing or out of range value"),
            @ApiResponse(responseCode = "403", description = "Only an administrator may change the scoring"),
            @ApiResponse(responseCode = "404", description = "No such group")
    })
    @PutMapping("/{groupId}/scoring-rules")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void saveScoringRules(@Parameter(description = "Group id") @PathVariable UUID groupId,
                          @Valid @RequestBody SaveScoringRulesRequest request) {
        commandService.saveScoringRules(groupId, request.toValues());
    }

    @Operation(summary = "Score by the default rules again",
            description = "Administrators only. Drops the group's own numbers; a group already on the default "
                    + "ruleset is left as it is rather than told off.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "Only an administrator may change the scoring"),
            @ApiResponse(responseCode = "404", description = "No such group")
    })
    @DeleteMapping("/{groupId}/scoring-rules")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetScoringRules(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        commandService.resetScoringRules(groupId);
    }

    @Operation(summary = "Join a group with an invite code",
            description = "The code is the invitation, not the group id: a code can be rotated and a group "
                    + "id cannot, which is what makes removing somebody stick. Joining twice is harmless: "
                    + "the answer says so in alreadyMember and changes nothing.")
    @ApiResponse(responseCode = "404", description = "No group answers to that code")
    @PostMapping("/join")
    GroupJoinView join(@Valid @RequestBody JoinGroupRequest request) {
        JoinOutcome outcome = ConflictRetry.call(() -> commandService.joinByCode(request.code()));
        return new GroupJoinView(outcome.alreadyMember(), queryService.detail(outcome.groupId()));
    }

    @Operation(summary = "Issue a new invite code",
            description = "Owner only. The previous code stops working immediately, which is how an "
                    + "invitation is taken back. Removing a member rotates it too.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "Only the owner may rotate the code"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @PostMapping("/{groupId}/invite-code")
    InviteCodeView rotateInviteCode(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        return new InviteCodeView(commandService.rotateInviteCode(groupId));
    }

    @Operation(summary = "Leave a group",
            description = "The owner cannot leave. Hand the group over first or dissolve it, so a group is "
                    + "never left with nobody able to manage it.")
    @ApiResponses({
            @ApiResponse(responseCode = "409", description = "The owner has to hand the group over or dissolve it"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @DeleteMapping("/{groupId}/members/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        commandService.leave(groupId);
    }

    @Operation(summary = "Remove somebody from the group",
            description = "Owner only. The owner cannot remove themselves this way either: they hand the "
                    + "group over or dissolve it, so a group is never left without somebody running it.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "Only the owner may remove members"),
            @ApiResponse(responseCode = "409", description = "The owner has to hand the group over or dissolve it"),
            @ApiResponse(responseCode = "422", description = "That player is not in this group"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @DeleteMapping("/{groupId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@Parameter(description = "Group id") @PathVariable UUID groupId,
                      @Parameter(description = "Player to remove") @PathVariable UUID memberId) {
        commandService.removeMember(groupId, memberId);
    }

    @Operation(summary = "Hand the group over to another member",
            description = "Owner only, and only to somebody already in the group. The previous owner stays "
                    + "on as an ordinary member.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "Only the owner may hand a group over"),
            @ApiResponse(responseCode = "422", description = "The chosen player is not in this group"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @PutMapping("/{groupId}/owner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void handOver(@Parameter(description = "Group id") @PathVariable UUID groupId,
                  @Valid @RequestBody HandOverRequest request) {
        commandService.handOver(groupId, request.userId());
    }

    @Operation(summary = "Dissolve a group",
            description = "Owner only. Predictions are not group-scoped, so nobody loses points or bets and "
                    + "the group simply stops existing.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "Only the owner may dissolve a group"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @DeleteMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dissolve(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        commandService.dissolve(groupId);
    }
}
