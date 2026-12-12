package com.fiply.friends.internal.web;

import com.fiply.friends.internal.FriendService;
import com.fiply.friends.internal.FriendshipView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminFriendController {

    private final FriendService friendService;

    @Operation(summary = "A player's friends",
            description = "The friends list as the player sees it in GET /api/me/friends. An unknown account reads "
                    + "as an empty list.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/users/{userId}/friends")
    List<FriendshipView> friends(@Parameter(description = "Account id") @PathVariable UUID userId) {
        return friendService.friendsOf(userId);
    }
}
