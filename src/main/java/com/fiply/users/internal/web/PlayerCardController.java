package com.fiply.users.internal.web;

import com.fiply.users.internal.PlayerCard;
import com.fiply.users.internal.PlayerCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Players", description = "Other players, as anyone signed in may see them.")
@RestController
@RequestMapping("/api/users/{userId}")
@RequiredArgsConstructor
class PlayerCardController {

    private final PlayerCardService playerCardService;

    @Operation(summary = "Another player's nickname and avatar",
            description = "For a profile opened from a link, where no ranking or group row has brought the "
                    + "name and avatar along. A deleted account answers 404, the same as a player who does not "
                    + "exist, as GET /api/users/{userId}/rank does.")
    @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted")
    @GetMapping
    PlayerCard card(@Parameter(description = "The player") @PathVariable UUID userId) {
        return playerCardService.cardOf(userId);
    }
}
