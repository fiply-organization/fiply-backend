package com.fiply.groups.internal.web;

import com.fiply.groups.internal.ConflictRetry;
import com.fiply.groups.internal.GroupCommandService;
import com.fiply.groups.internal.GroupInviteOption;
import com.fiply.groups.internal.GroupQueryService;
import com.fiply.groups.internal.JoinOutcome;
import com.fiply.groups.internal.WaitingGroupInvitation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Groups", description = "Creating groups, joining them and managing the one you own.")
@RestController
@RequiredArgsConstructor
class GroupInvitationController {

    private final GroupCommandService commandService;
    private final GroupQueryService queryService;

    @Operation(summary = "My groups as seen from another player's profile",
            description = "Every group of the caller, ordered by name, with where that player stands towards it "
                    + "(MEMBER, INVITED or INVITABLE) and whether the group is full. One read for the \"Zaproś do "
                    + "grupy\" list instead of reading each group.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player, which includes a deleted account, one "
                    + "that has not chosen a nickname yet and one that blocked the caller"),
            @ApiResponse(responseCode = "409", description = "The caller blocked the player; \"reason\" is "
                    + "PLAYER_BLOCKED")
    })
    @GetMapping("/api/users/{userId}/group-invite-options")
    List<GroupInviteOption> inviteOptions(@Parameter(description = "The player to invite") @PathVariable UUID userId) {
        return queryService.inviteOptions(userId);
    }

    @Operation(summary = "Group invitations waiting for me",
            description = "Newest first, at most one per group. An invitation goes away when it is accepted or "
                    + "declined, taken back by its sender, when the caller joins the group another way, or when the "
                    + "group disappears.")
    @GetMapping("/api/me/groups/invitations")
    List<WaitingGroupInvitation> waiting() {
        return queryService.waitingInvitations();
    }

    @Operation(summary = "Accept a group invitation",
            description = "The caller joins the group and its owner hears about it under the groups switch, as "
                    + "when somebody joins with the code. A full group keeps the invitation, so it can be accepted "
                    + "once somebody leaves.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No invitation to that group is waiting for the caller"),
            @ApiResponse(responseCode = "409", description = "The caller has not chosen a nickname yet, "
                    + "\"reason\" is NICKNAME_REQUIRED; or the group is full, \"reason\" is GROUP_FULL and "
                    + "\"limit\" its member limit; or the caller is already in as many groups as a player may be, "
                    + "\"reason\" is GROUP_LIMIT_REACHED and \"limit\" that number")
    })
    @PostMapping("/api/me/groups/invitations/{groupId}")
    GroupJoinView accept(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        JoinOutcome outcome = ConflictRetry.call(() -> commandService.acceptInvitation(groupId));
        return new GroupJoinView(outcome.alreadyMember(), queryService.detail(outcome.groupId()));
    }

    @Operation(summary = "Decline a group invitation",
            description = "The sender is not told. With nothing to decline it still answers 204.")
    @DeleteMapping("/api/me/groups/invitations/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        commandService.declineInvitation(groupId);
    }
}
