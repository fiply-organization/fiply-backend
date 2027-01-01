package com.fiply.achievements.internal.web;

import com.fiply.achievements.internal.AchievementService;
import com.fiply.achievements.internal.PlayerAchievementsView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Achievements")
@RestController
@RequiredArgsConstructor
class PlayerAchievementController {

    private final AchievementService achievementService;

    @Operation(summary = "Another player's achievements",
            description = "For any player, like the rank: only achievements with at least one level, in the same "
                    + "order as my own, with the earned levels and without the count. Empty for a player with none. "
                    + "Skip an item whose key this version of the app does not know.")
    @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted")
    @GetMapping("/api/users/{userId}/achievements")
    PlayerAchievementsView playerAchievements(@Parameter(description = "The player") @PathVariable UUID userId) {
        return achievementService.of(userId);
    }
}
