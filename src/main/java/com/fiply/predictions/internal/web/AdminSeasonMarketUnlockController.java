package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.SeasonMarketUnlock;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin/season-markets/unlock")
@RequiredArgsConstructor
class AdminSeasonMarketUnlockController {

    private final SeasonMarketUnlock unlock;

    @Schema(name = "SeasonMarketUnlock", description = "The switch that reopens season-long picks closed by "
            + "their deadline, in every competition's current season")
    record UnlockView(
            @NotNull @Schema(description = "True while closed markets of current seasons take picks again")
            Boolean unlocked,
            @Nullable @Schema(description = "When the reopened markets close again, sent to players as their "
                    + "deadline. Past it they are CLOSED with no need to turn the switch off. Null keeps them open "
                    + "until the switch is turned off, with a null deadline. A request without it clears it",
                    example = "2027-01-01T00:00:00+01:00")
            OffsetDateTime closesAt,
            @Nullable @Schema(description = "When the switch was last flipped; ignored in a request")
            OffsetDateTime changedAt) {
    }

    @Operation(summary = "Season-long picks unlock",
            description = "Whether season-long markets closed by their deadline are open again, and until when.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping
    UnlockView state() {
        return toView(unlock.state());
    }

    @Operation(summary = "Turn the season-long picks unlock on or off",
            description = "On: every market of a current season that its deadline closed is OPEN again, with "
                    + "closesAt as its deadline (null when closesAt is not set), and players can place or change their picks; other players' picks and the "
                    + "distribution hide again while it lasts. Markets already resolved, markets still waiting "
                    + "to open and seasons whose last fixture is played stay as they are. Off: those markets "
                    + "close again with every pick placed meanwhile kept.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "unlocked is missing"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @PutMapping
    UnlockView set(@Valid @RequestBody UnlockView request) {
        return toView(unlock.set(request.unlocked(), request.closesAt()));
    }

    private static UnlockView toView(SeasonMarketUnlock.State state) {
        return new UnlockView(state.unlocked(), state.closesAt(), state.changedAt());
    }
}
