package com.fiply.friends.internal.web;

import com.fiply.friends.internal.ConflictRetry;
import com.fiply.friends.internal.FriendInvitations;
import com.fiply.friends.internal.FriendLinkView;
import com.fiply.friends.internal.FriendService;
import com.fiply.friends.internal.FriendshipView;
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

import java.util.List;
import java.util.UUID;

@Tag(name = "Friends", description = "Friends are players who accepted each other; the Ranking tab's "
        + "\"Znajomi\" standing is them and the signed-in player.")
@RestController
@RequestMapping("/api/me/friends")
@RequiredArgsConstructor
class FriendController {

    private final FriendService friendService;

    @Operation(summary = "My friends",
            description = "Accepted friendships only, the most recent first. Invitations still waiting are under "
                    + "/invitations.")
    @GetMapping
    List<FriendshipView> friends() {
        return friendService.friends();
    }

    @Operation(summary = "Invitations waiting for an answer",
            description = "Both directions: the ones sent to me, to accept with PUT or decline with DELETE on "
                    + "/api/me/friends/{userId}, and the ones I sent, to withdraw with that same DELETE.")
    @GetMapping("/invitations")
    FriendInvitations invitations() {
        return friendService.invitations();
    }

    @Operation(summary = "My personal invitation link",
            description = "The code to put in the link the player shares. It is issued on first request and "
                    + "stays the same until rotated. Whoever opens the link becomes the player's friend at once, "
                    + "because sharing it is the invitation.")
    @GetMapping("/link")
    FriendLinkView link() {
        return ConflictRetry.call(friendService::myLink);
    }

    @Operation(summary = "Issue a new code for my invitation link",
            description = "The previous link stops working immediately; friends made through it stay friends.")
    @PostMapping("/link")
    FriendLinkView rotateLink() {
        return ConflictRetry.call(friendService::rotateLink);
    }

    @Operation(summary = "Whose invitation link this is",
            description = "Reads the link's owner and where the caller stands with them, without changing "
                    + "anything, so the app can ask before POST /by-link makes them friends. Case, spaces and a "
                    + "dash in the code do not matter.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No player answers to that code: it is unknown, "
                    + "was replaced by a new one, or its owner's account is gone. A link whose owner blocked the "
                    + "caller answers the same"),
            @ApiResponse(responseCode = "409", description = "The caller blocked the link's owner; \"reason\" is "
                    + "PLAYER_BLOCKED"),
            @ApiResponse(responseCode = "422", description = "The link is the caller's own")
    })
    @GetMapping("/by-link/{code}")
    FriendshipView linkOwner(@Parameter(description = "The code from the link", example = "7X3K9QMF")
                             @PathVariable String code) {
        return friendService.linkOwner(code);
    }

    @Operation(summary = "Open somebody's invitation link",
            description = "Makes the signed-in player and the link's owner friends straight away, and tells the "
                    + "owner by push. Opening it again changes nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No player answers to that code, which includes an "
                    + "owner who blocked the caller"),
            @ApiResponse(responseCode = "409", description = "\"reason\" says why: NICKNAME_REQUIRED (the caller "
                    + "has not chosen a nickname yet) or PLAYER_BLOCKED (the caller blocked the link's owner)"),
            @ApiResponse(responseCode = "422", description = "The link is the caller's own")
    })
    @PostMapping("/by-link")
    FriendshipView befriendByLink(@Valid @RequestBody FriendLinkRequest request) {
        return ConflictRetry.call(() -> friendService.befriendByLink(request.code()));
    }

    @Operation(summary = "Invite a player by nickname",
            description = "Looks the nickname up regardless of case and surrounding spaces. With no relation yet "
                    + "this sends an invitation and a push, and the answer's state is INVITED_BY_ME; when that "
                    + "player has already invited the caller, it accepts and the state is FRIENDS. Every other "
                    + "case has its own answer below. Guessing nicknames is held back by the same per-address "
                    + "limit as signing in.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No player goes by that nickname, which includes a "
                    + "player who blocked the caller"),
            @ApiResponse(responseCode = "409", description = "\"reason\" says why: ALREADY_INVITED (the caller "
                    + "invited that player before and the invitation still waits), ALREADY_FRIENDS, "
                    + "NICKNAME_REQUIRED (the caller has not chosen a nickname yet), or PLAYER_BLOCKED (the caller "
                    + "blocked that player)"),
            @ApiResponse(responseCode = "422", description = "The nickname is the caller's own"),
            @ApiResponse(responseCode = "429", description = "Too many attempts from this address; wait the "
                    + "seconds in Retry-After")
    })
    @PostMapping("/by-login")
    FriendshipView inviteByLogin(@Valid @RequestBody FriendLoginRequest request) {
        return ConflictRetry.call(() -> friendService.inviteByLogin(request.login()));
    }

    @Operation(summary = "Where I stand with a player",
            description = "NONE, INVITED_BY_ME, INVITED_ME or FRIENDS, for the row on another player's profile.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player"),
            @ApiResponse(responseCode = "422", description = "The player asked about is the caller")
    })
    @GetMapping("/{userId}")
    FriendshipView relation(@Parameter(description = "The other player") @PathVariable UUID userId) {
        return friendService.relation(userId);
    }

    @Operation(summary = "Invite a player, or accept their invitation",
            description = "Any player can be invited, from a group, from the ranking or anywhere else. With no "
                    + "relation yet this sends an invitation and a push; when the other player has already "
                    + "invited the caller, it accepts and they become friends. Calling it again changes nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player, which includes a player who blocked "
                    + "the caller"),
            @ApiResponse(responseCode = "409", description = "\"reason\" says why: NICKNAME_REQUIRED (the caller "
                    + "has not chosen a nickname yet) or PLAYER_BLOCKED (the caller blocked that player)"),
            @ApiResponse(responseCode = "422", description = "The player invited is the caller"),
            @ApiResponse(responseCode = "429", description = "The caller already sent 20 invitations today (UTC), "
                    + "\"reason\" is FRIEND_INVITE_LIMIT_REACHED; Retry-After carries the seconds until midnight UTC. "
                    + "Accepting an invitation is never limited, and POST /by-login counts against the same 20")
    })
    @PutMapping("/{userId}")
    FriendshipView befriend(@Parameter(description = "The other player") @PathVariable UUID userId) {
        return ConflictRetry.call(() -> friendService.befriend(userId));
    }

    @Operation(summary = "End the relation with a player",
            description = "Removes a friend, withdraws the invitation the caller sent or declines the one they "
                    + "got, whichever there is. With no relation it does nothing, so it is safe to repeat. To "
                    + "withdraw or decline an invitation without risking a friendship it may have turned into "
                    + "meanwhile, use DELETE /api/me/friends/{userId}/invitation.")
    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unfriend(@Parameter(description = "The other player") @PathVariable UUID userId) {
        friendService.unfriend(userId);
    }

    @Operation(summary = "Withdraw or decline an invitation, and nothing else",
            description = "Removes the waiting invitation between the caller and the player, whichever way it "
                    + "goes. A friendship is never removed here: when the invitation has already been accepted, "
                    + "it answers 409 so the app can refresh its lists. With no relation it does nothing, so it "
                    + "is safe to repeat.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "No invitation is left between the two"),
            @ApiResponse(responseCode = "409", description = "The two are friends already; \"reason\" is "
                    + "ALREADY_FRIENDS")
    })
    @DeleteMapping("/{userId}/invitation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dropInvitation(@Parameter(description = "The other player") @PathVariable UUID userId) {
        friendService.dropInvitation(userId);
    }
}
