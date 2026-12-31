package com.fiply.achievements.internal.web;

import com.fiply.achievements.internal.BadgeService;
import com.fiply.achievements.internal.BadgesView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

@Tag(name = "Monthly badges", description = "One challenge a month, the same for every player. Badges carry no "
        + "points. Earning one sends a single push with data.type BADGE_EARNED and data.badgeKey, and one that was earned is never taken away.")
@RestController
@RequestMapping("/api/me/badges")
@RequiredArgsConstructor
class BadgeController {

    private final BadgeService badgeService;

    @Operation(summary = "My monthly badges",
            description = "The running challenge with my progress, and the badges I have earned. A match belongs to "
                    + "the month it kicks off in, so the badge of a month can still arrive after its end, when the "
                    + "last matches are settled. Void bets and season markets do not count.")
    @GetMapping
    BadgesView badges() {
        return badgeService.mine();
    }

    @Operation(summary = "Mark badges as seen",
            description = "Sets seen on the earned badges with these keys. Sending a key twice, or one that is not "
                    + "earned, changes nothing.")
    @ApiResponse(responseCode = "204", description = "Marked")
    @ApiResponse(responseCode = "400", description = "keys is missing, empty or too long")
    @PostMapping("/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void seen(@Valid @RequestBody SeenRequest request) {
        badgeService.markSeen(request.keys());
    }

    @Schema(name = "BadgesSeenRequest", description = "The badges the app has shown")
    record SeenRequest(
            @Schema(description = "Keys of the badges shown", example = "[\"2027-01\"]")
            @NotEmpty(message = "keys is required")
            @Size(max = 100, message = "keys can have at most 100 items")
            List<@NotNull(message = "a key cannot be null") String> keys
    ) {
    }
}
