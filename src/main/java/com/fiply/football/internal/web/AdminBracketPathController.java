package com.fiply.football.internal.web;

import com.fiply.football.FootballApi;
import com.fiply.football.KnockoutRound;
import com.fiply.football.internal.BracketPaths;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin/competitions/{id}/seasons/{season}/bracket-path")
@RequiredArgsConstructor
class AdminBracketPathController {

    private final BracketPaths bracketPaths;
    private final FootballApi footballApi;
    private final AdminActions adminActions;

    @Schema(name = "BracketPathTie", description = "One tie of the round the path starts at, by its two teams in "
            + "either order")
    record PathTieView(@NotNull @Schema(description = "Team apiId") Long firstTeamApiId,
                       @NotNull @Schema(description = "Team apiId") Long secondTeamApiId) {
    }

    @Schema(name = "BracketPath", description = "The drawn path of a knockout phase: the ties of one round in "
            + "bracket order, top to bottom. Neighbours meet in the next round - the winners of ties 1 and 2 play "
            + "each other, then 3 and 4 - and so on up to the final, so the order alone fixes every later pairing.")
    record BracketPathView(
            @NotNull @Schema(description = "Round the path starts at, ROUND_OF_128 to SEMI_FINALS: in the UEFA "
                    + "competitions ROUND_OF_16, whose draw fixes the rest") KnockoutRound round,
            @NotEmpty @Schema(description = "Every tie of that round, each exactly once, in bracket order")
            List<@Valid @NotNull PathTieView> ties) {
    }

    @Operation(summary = "Bracket path of a season",
            description = "The path stored for the season, as entered. 404 when none is stored: the bracket then "
                    + "shows only the rounds whose fixtures exist.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such season, or no path stored for it")
    })
    @GetMapping
    BracketPathView path(@Parameter(description = "Competition apiId") @PathVariable long id,
                         @Parameter(description = "Season year") @PathVariable int season) {
        requireSeason(id, season);
        return bracketPaths.find(id, season)
                .map(AdminBracketPathController::toView)
                .orElseThrow(() -> new BracketPathNotFoundException(id, season));
    }

    @Operation(summary = "Enter the bracket path after the draw",
            description = "Replaces the season's path. Every tie has to be one of the round's fixtures already "
                    + "synced, so enter it once the draw's fixtures are in. From then on the bracket carries the "
                    + "later rounds as ties without teams, with feeders, and lays every round out in this order. "
                    + "Ties the provider adds later take their places by their teams.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A field is missing"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such season"),
            @ApiResponse(responseCode = "422", description = "The round cannot start a path, the number of ties "
                    + "is not the round's, a team appears twice, or a tie is not among the round's fixtures")
    })
    @PutMapping
    BracketPathView replace(@Parameter(description = "Competition apiId") @PathVariable long id,
                            @Parameter(description = "Season year") @PathVariable int season,
                            @Valid @RequestBody BracketPathView request) {
        requireSeason(id, season);
        BracketPathView saved = toView(bracketPaths.replace(id, season, new BracketPaths.Path(request.round(),
                request.ties().stream()
                        .map(tie -> new BracketPaths.Pair(tie.firstTeamApiId(), tie.secondTeamApiId()))
                        .toList())));
        adminActions.record("REPLACE_BRACKET_PATH", "SEASON", id + ":" + season,
                "round " + request.round() + ", " + request.ties().size() + " ties");
        return saved;
    }

    @Operation(summary = "Remove the bracket path",
            description = "The bracket goes back to the rounds whose fixtures exist. Removing a path that is not "
                    + "there is not an error.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Path removed"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such season")
    })
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear(@Parameter(description = "Competition apiId") @PathVariable long id,
               @Parameter(description = "Season year") @PathVariable int season) {
        requireSeason(id, season);
        bracketPaths.clear(id, season);
        adminActions.record("CLEAR_BRACKET_PATH", "SEASON", id + ":" + season, null);
    }

    private void requireSeason(long id, int season) {
        if (footballApi.season(id, season).isEmpty()) {
            throw new SeasonNotFoundException(id, season);
        }
    }

    private static BracketPathView toView(BracketPaths.Path path) {
        return new BracketPathView(path.round(), path.ties().stream()
                .map(pair -> new PathTieView(pair.firstTeamApiId(), pair.secondTeamApiId()))
                .toList());
    }
}
