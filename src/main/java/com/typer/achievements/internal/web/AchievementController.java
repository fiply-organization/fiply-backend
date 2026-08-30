package com.typer.achievements.internal.web;

import com.typer.achievements.internal.AchievementService;
import com.typer.achievements.internal.AchievementView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Achievements", description = "Badges the player has earned and how far they are from the rest. "
        + "Badges carry no points: they recognise what a player has done, they do not change the game.")
@RestController
@RequestMapping("/api/me/achievements")
@RequiredArgsConstructor
class AchievementController {

    private final AchievementService achievementService;

    @Operation(summary = "My badges",
            description = "Every badge in the game in a fixed order, each with whether it is earned, when, "
                    + "and how far along the player is. Badges are worked out after a match is settled, so a "
                    + "badge earned by the latest result appears once that settlement has been processed.")
    @GetMapping
    List<AchievementView> achievements() {
        return achievementService.mine();
    }
}
