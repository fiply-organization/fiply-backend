package com.fiply.achievements.internal.web;

import com.fiply.achievements.internal.AchievementSeen;
import com.fiply.achievements.internal.AchievementService;
import com.fiply.achievements.internal.AchievementsView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Achievements", description = "Long-term goals with up to seven levels each. They carry no points, send "
        + "no push, and a level once earned is never taken away.")
@RestController
@RequestMapping("/api/me/achievements")
@RequiredArgsConstructor
class AchievementController {

    private final AchievementService achievementService;

    @Operation(summary = "My achievements",
            description = "Every achievement in a fixed order, started or not, with my count and my level. All my "
                    + "settled bets count, also those from before achievements existed. Void bets and season markets "
                    + "do not count. Skip an item whose key this version of the app does not know.")
    @GetMapping
    AchievementsView achievements() {
        return achievementService.mine();
    }

    @Operation(summary = "Mark achievement levels as seen",
            description = "Raises seenLevel of each achievement sent to the given level, never above the earned one "
                    + "and never down. Sending the same level twice, or an unknown key, changes nothing.")
    @ApiResponse(responseCode = "204", description = "Marked")
    @ApiResponse(responseCode = "400",
            description = "items is missing, empty or too long, or an item has no key or a level below 1")
    @PostMapping("/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void achievementsSeen(@Valid @RequestBody SeenRequest request) {
        achievementService.markSeen(request.items().stream()
                .map(item -> new AchievementSeen(item.key(), item.level()))
                .toList());
    }

    @Schema(name = "AchievementsSeenRequest", description = "The levels the app has shown")
    record SeenRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            @NotEmpty(message = "items is required")
            @Size(max = 100, message = "items can have at most 100 items")
            List<@NotNull(message = "an item cannot be null") @Valid SeenItem> items
    ) {
    }

    @Schema(name = "AchievementSeen")
    record SeenItem(
            @Schema(example = "SCORERS", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank(message = "key is required") String key,
            @Schema(description = "Highest level shown", example = "2",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            @Min(value = 1, message = "level must be at least 1") int level
    ) {
    }
}
