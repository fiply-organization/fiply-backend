package com.fiply.achievements.internal.web;

import com.fiply.achievements.internal.BadgeService;
import com.fiply.achievements.internal.PlayerBadgesView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Monthly badges")
@RestController
@RequiredArgsConstructor
class PlayerBadgeController {

    private final BadgeService badgeService;

    @Operation(summary = "Another player's monthly badges",
            description = "For any player, like the rank: only the badges already earned. Empty for a player with "
                    + "none.")
    @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted")
    @GetMapping("/api/users/{userId}/badges")
    PlayerBadgesView playerBadges(@Parameter(description = "The player") @PathVariable UUID userId) {
        return badgeService.of(userId);
    }
}
