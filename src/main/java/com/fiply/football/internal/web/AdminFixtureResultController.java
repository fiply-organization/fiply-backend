package com.fiply.football.internal.web;

import com.fiply.football.internal.FixtureResultOverrides;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin/fixtures/{fixtureId}/result")
@RequiredArgsConstructor
class AdminFixtureResultController {

    private final FixtureResultOverrides overrides;

    @Schema(name = "AdminFixtureResultRequest", description = "The 90-minute score to settle with.")
    record OverrideRequest(
            @NotNull(message = "home is required") @Min(value = 0, message = "home is at least 0")
            @Max(value = 30, message = "home is at most 30") @Schema(example = "2") Integer home,
            @NotNull(message = "away is required") @Min(value = 0, message = "away is at least 0")
            @Max(value = 30, message = "away is at most 30") @Schema(example = "1") Integer away
    ) {
    }

    @Operation(summary = "A match's settled result",
            description = "The 90-minute score settlement uses, whether an admin's result stands in for the "
                    + "provider's, and what the provider reports.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such fixture")
    })
    @GetMapping
    FixtureResultOverrides.ResultView result(@Parameter(description = "API-Football fixture id", example = "1208021")
                                             @PathVariable long fixtureId) {
        return overrides.view(fixtureId);
    }

    @Operation(summary = "Override a finished match's result",
            description = "For a score the provider got wrong and does not fix. The 90-minute score is replaced "
                    + "with this one, which the provider's later updates no longer change, and every bet on the "
                    + "match is settled again with it, points and ranks following. Players see it as the "
                    + "match's score too, unless the match went to extra time. Scorers, assists and cards still "
                    + "come from the provider. Only for a finished match that has been settled once.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing or out-of-range goals"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such fixture"),
            @ApiResponse(responseCode = "409", description = "The match is not finished and settled yet")
    })
    @PutMapping
    FixtureResultOverrides.ResultView override(@Parameter(description = "API-Football fixture id", example = "1208021")
                                               @PathVariable long fixtureId,
                                               @Valid @RequestBody OverrideRequest request) {
        return overrides.override(adminId(), fixtureId, request.home(), request.away());
    }

    @Operation(summary = "Put a match back on the provider's result",
            description = "Drops the admin's result and settles the bets again with the provider's. Changes "
                    + "nothing when no override stands.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such fixture")
    })
    @DeleteMapping
    FixtureResultOverrides.ResultView clear(@Parameter(description = "API-Football fixture id", example = "1208021")
                                            @PathVariable long fixtureId) {
        return overrides.clear(adminId(), fixtureId);
    }

    private static UUID adminId() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
            throw new IllegalStateException("Authenticated JWT required to resolve the admin");
        }
        return UUID.fromString(token.getToken().getSubject());
    }
}
