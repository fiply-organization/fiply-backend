package com.fiply.groups.internal.web;

import com.fiply.groups.internal.ConflictRetry;
import com.fiply.groups.internal.GroupCommandService;
import com.fiply.groups.internal.GroupDetail;
import com.fiply.groups.internal.GroupInvitation;
import com.fiply.groups.internal.GroupQueryService;
import com.fiply.groups.internal.JoinOutcome;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Groups", description = "Creating groups, joining them and managing the one you own.")
@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
class GroupController {

    private static final String WRONG_CODES = "Too many wrong codes in a row, here and in the other code "
            + "endpoint together: \"reason\" is TOO_MANY_WRONG_CODES, \"limit\" how many lock the entry and "
            + "\"retryAfterSeconds\" (also the Retry-After header) when it opens again. Even a right code is "
            + "refused until then; a code that finds a group starts the count again";

    private final GroupCommandService commandService;
    private final GroupQueryService queryService;

    @Operation(summary = "Create a group",
            description = "The caller becomes its owner. Competitions are optional and can be changed later; "
                    + "the group tracks the current season of each. Answers with the whole group, invite code "
                    + "included, so the app can show the code straight away without asking again.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing name"),
            @ApiResponse(responseCode = "409", description = "The caller has not chosen a nickname yet, "
                    + "\"reason\" is NICKNAME_REQUIRED; or the list has more competitions than a group may "
                    + "play, \"reason\" is COMPETITION_LIMIT_REACHED and \"limit\" the most allowed; or the "
                    + "caller has already created as many groups as they may, \"reason\" is "
                    + "GROUP_CREATION_LIMIT_REACHED and \"limit\" that number (GET /api/me/groups/limits); or the "
                    + "caller is already in as many groups as a player may be, \"reason\" is GROUP_LIMIT_REACHED"),
            @ApiResponse(responseCode = "422", description = "A competition has no current season to track")
    })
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
            description = "Owner only. A competition list that is present replaces the active competitions "
                    + "wholesale, so send the full set; omitting the field leaves them untouched. A competition "
                    + "added joins with its current season, a season being played cannot be dropped until it "
                    + "ends, and a finished season stays with the group for good. The next season of a "
                    + "competition is never added by itself: once a season has ended, send the competition "
                    + "again to play its next one.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing name"),
            @ApiResponse(responseCode = "403", description = "Only the owner may change a group"),
            @ApiResponse(responseCode = "409", description = "The list drops a competition being played, "
                    + "\"reason\" is COMPETITION_IN_PLAY; or it is longer than the limit and than the active "
                    + "list, \"reason\" is COMPETITION_LIMIT_REACHED and \"limit\" the most allowed. A group "
                    + "already over the limit may keep or shorten its list. A competition whose season the group "
                    + "already played to the end, while its next season is not out yet, \"reason\" is "
                    + "SEASON_FINISHED"),
            @ApiResponse(responseCode = "422", description = "A competition added has no current season to track"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @PutMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@Parameter(description = "Group id") @PathVariable UUID groupId,
                @Valid @RequestBody SaveGroupRequest request) {
        commandService.update(groupId, request.name(), request.leagueApiIds());
    }

    @Operation(summary = "Which group an invite code leads to",
            description = "Reads the group behind the code without joining it, so the app can show an invitation "
                    + "card before POST /join. Case, spaces and a dash in the code do not matter. A \"from\" token "
                    + "that is unknown or belongs to somebody who has left only leaves invitedBy empty")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No group answers to that code: it is unknown or was "
                    + "replaced by a new one. It counts as a wrong code"),
            @ApiResponse(responseCode = "429", description = WRONG_CODES)
    })
    @GetMapping("/by-code/{code}")
    GroupInvitation byCode(@Parameter(description = "The code from the invitation link", example = "7X3K9QMF")
                           @PathVariable String code,
                           @Parameter(description = "The \"from\" token from the invitation link: the sharing "
                                   + "member's GroupDetail.shareToken", example = "K7MQ2XW9PRTA")
                           @RequestParam(required = false) String from) {
        return queryService.invitation(code, from);
    }

    @Operation(summary = "Join a group with an invite code",
            description = "The code is the invitation, not the group id: a code can be rotated and a group "
                    + "id cannot, which is what makes removing somebody stick. Joining twice is harmless: "
                    + "the answer says so in alreadyMember and changes nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No group answers to that code. It counts as a "
                    + "wrong code"),
            @ApiResponse(responseCode = "429", description = WRONG_CODES),
            @ApiResponse(responseCode = "409", description = "The caller has not chosen a nickname yet, "
                    + "\"reason\" is NICKNAME_REQUIRED; or the group is full, \"reason\" is GROUP_FULL and "
                    + "\"limit\" its member limit; or the caller is already in as many groups as a player may be, "
                    + "\"reason\" is GROUP_LIMIT_REACHED and \"limit\" that number. A member joining again gets "
                    + "alreadyMember instead")
    })
    @PostMapping("/join")
    GroupJoinView join(@Valid @RequestBody JoinGroupRequest request) {
        JoinOutcome outcome = ConflictRetry.call(() -> commandService.joinByCode(request.code()));
        return new GroupJoinView(outcome.alreadyMember(), queryService.detail(outcome.groupId()));
    }

    @Operation(summary = "Invite a particular player to the group",
            description = "Any member may invite, not only the owner. The player gets a push (switch groupInvites) "
                    + "and finds the invitation in GET /api/me/groups/invitations, where they accept or decline it. "
                    + "A group has one invitation per player, whoever sent it. A waiting invitation does not hold a "
                    + "place: the member limit is checked again on accepting. GET "
                    + "/api/users/{userId}/group-invite-options tells in advance which groups would refuse.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such group you belong to; or no such player, "
                    + "which includes a deleted account, one that has not chosen a nickname yet and one that "
                    + "blocked the caller"),
            @ApiResponse(responseCode = "409", description = "\"reason\" says why: NICKNAME_REQUIRED, the caller "
                    + "has not chosen a nickname yet; ALREADY_MEMBER, the player is in the group; PLAYER_BLOCKED, "
                    + "the caller blocked the player; ALREADY_INVITED, "
                    + "the player already has an invitation to it; GROUP_FULL, the group has no room, \"limit\" "
                    + "its member limit; INVITEE_GROUP_LIMIT_REACHED, the player is in as many groups as a player "
                    + "may be, \"limit\" that number"),
            @ApiResponse(responseCode = "429", description = "The caller sent as many group invitations today (UTC) "
                    + "as a player may: \"reason\" is GROUP_INVITE_LIMIT_REACHED, \"limit\" that number and "
                    + "\"retryAfterSeconds\" (also the Retry-After header) the time to midnight UTC. Refused "
                    + "invitations do not count")
    })
    @PostMapping("/{groupId}/invitations")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void invite(@Parameter(description = "Group id") @PathVariable UUID groupId,
                @Valid @RequestBody InviteMemberRequest request) {
        commandService.invite(groupId, request.userId());
    }

    @Operation(summary = "Take back an invitation I sent",
            description = "For \"Cofnij\" right after inviting. Removes only an invitation the caller sent; "
                    + "with nothing to take back it still answers 204.")
    @ApiResponse(responseCode = "409", description = "The player has already accepted, \"reason\" is "
            + "ALREADY_MEMBER")
    @DeleteMapping("/{groupId}/invitations/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelInvitation(@Parameter(description = "Group id") @PathVariable UUID groupId,
                          @Parameter(description = "The invited player") @PathVariable UUID userId) {
        commandService.cancelInvitation(groupId, userId);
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
            description = "An owner with other players in the group hands it over first, so a group is never "
                    + "left with nobody able to manage it. A group cannot be dissolved: when the last player "
                    + "leaves, the group goes with them.")
    @ApiResponses({
            @ApiResponse(responseCode = "409", description = "The owner has to hand the group over to another "
                    + "member first"),
            @ApiResponse(responseCode = "404", description = "No such group you belong to")
    })
    @DeleteMapping("/{groupId}/members/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(@Parameter(description = "Group id") @PathVariable UUID groupId) {
        commandService.leave(groupId);
    }

    @Operation(summary = "Remove somebody from the group",
            description = "Owner only, and only while none of the group's competitions is being played; "
                    + "GroupDetail.membersRemovable says so in advance. The owner cannot remove themselves "
                    + "this way: they leave the group, handing it over first if anybody else is in it.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "Only the owner may remove members"),
            @ApiResponse(responseCode = "409", description = "The owner tried to remove themselves, or a tracked "
                    + "competition is being played: then \"reason\" is MEMBER_REMOVAL_LOCKED"),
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
}
