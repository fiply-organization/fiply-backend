package com.typer.leaderboard.internal.web;

import com.typer.leaderboard.internal.LadderAround;
import com.typer.ranks.RankFamily;
import com.typer.leaderboard.internal.Leaderboard;
import com.typer.leaderboard.internal.LeaderboardQueryService;
import com.typer.leaderboard.internal.LeaderboardScope;
import com.typer.leaderboard.internal.RankLadder;
import com.typer.leaderboard.internal.RankLadderQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Leaderboard", description = "Standings by points, globally, among friends or inside a group, "
        + "and the rank ladder.")
@RestController
@RequestMapping("/api/leaderboard")
@RequiredArgsConstructor
class LeaderboardController {

    private final LeaderboardQueryService queryService;
    private final RankLadderQueryService ladderService;

    @Operation(summary = "Standing by points",
            description = "Three standings behind one endpoint. Default is global, lifetime points, listing only "
                    + "players who have scored at least once. \"scope=friends\" is your accepted friends and "
                    + "you, the Ranking tab's \"Znajomi\", also on lifetime points; with no friends yet it is you "
                    + "alone. \"groupId\" is one group, where every member appears, players yet to score "
                    + "included, sitting on zero, and the points are only those from the group's active seasons "
                    + "(\"Wszystkie aktywne rozgrywki\"), counted from each season's start, bets placed before "
                    + "the group tracked it included. Add \"leagueApiId\" and \"season\" to narrow a group "
                    + "standing to one of its seasons; a finished season answers with its frozen final standing. "
                    + "Level players share a place and are listed by accuracy, then by the player's id. "
                    + "\"around=ME\" opens on the page with your own row in the middle; from any page, "
                    + "previousCursor goes up and nextCursor goes down. Rows carry each player's current nick, "
                    + "also in a finished season's frozen standing: only who was in it is frozen. A deleted "
                    + "account leaves every standing, so everybody below moves up.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such group you belong to, or the group never "
                    + "tracked that season"),
            @ApiResponse(responseCode = "400", description = "Cursor was not issued by this endpoint, a group and "
                    + "the friends scope were asked for at once, or leagueApiId and season came apart or without "
                    + "a group")
    })
    @GetMapping
    Leaderboard standing(
            @Parameter(description = "GLOBAL (default) or FRIENDS, your accepted friends and you")
            @RequestParam(required = false, defaultValue = "GLOBAL") LeaderboardScope scope,
            @Parameter(description = "Limit the standing to one of your groups; omit for the global one")
            @RequestParam(required = false) UUID groupId,
            @Parameter(description = "With groupId and season: one competition season of the group")
            @RequestParam(required = false) Long leagueApiId,
            @Parameter(description = "With groupId and leagueApiId: that competition's season year",
                    example = "2025")
            @RequestParam(required = false) Integer season,
            @Parameter(description = "Rows per page, 20 by default and 100 at most")
            @RequestParam(required = false) Integer limit,
            @Parameter(description = "ME to open on the page with your own row in the middle; ignored with a "
                    + "cursor, and on the first page when you are not in the standing")
            @RequestParam(required = false) LadderAround around,
            @Parameter(description = "Opaque cursor from the previous page's nextCursor or previousCursor")
            @RequestParam(required = false) String cursor) {
        return queryService.standing(scope, groupId, leagueApiId, season, around, limit, cursor);
    }

    @Operation(summary = "Players by rank",
            description = "The rank ladder of the current rank season, the Ranking tab's list cut into tiers: "
                    + "best tier first, inside a tier by the bar the rank card shows, then by accuracy, then by "
                    + "the player's id, which never changes, so a tie never reorders on a rename. Players "
                    + "with fewer than 15 settled match bets in the season come last as UNRANKED, ordered by how "
                    + "many they have. \"scope=friends\" narrows it to your accepted friends and you, positions "
                    + "counted inside that set. \"around=ME\" opens on the page with your own row in the middle; "
                    + "from any page, previousCursor goes up and nextCursor goes down. Your own row is always on "
                    + "the ladder, at the bottom while you have no settled bet in the season (and on the "
                    + "UNRANKED family). An empty family answers an empty page, never a 404.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Unknown sport, or a cursor this endpoint did not issue")
    })
    @GetMapping("/ladder")
    RankLadder ladder(
            @Parameter(description = "Sport id; only \"football\" exists today")
            @RequestParam(required = false, defaultValue = "football") String sport,
            @Parameter(description = "GLOBAL (default) or FRIENDS, your accepted friends and you")
            @RequestParam(required = false, defaultValue = "GLOBAL") LeaderboardScope scope,
            @Parameter(description = "Narrow the ladder to one metal with all its divisions (GOLD is GOLD_1 to "
                    + "GOLD_5), or to MASTER or UNRANKED. Positions and previous positions are counted inside "
                    + "the narrowed ladder; placeInTier is unchanged")
            @RequestParam(required = false) RankFamily family,
            @Parameter(description = "ME to open on the page around your own row; ignored with a cursor, and "
                    + "from the top when your row is not in the narrowed ladder")
            @RequestParam(required = false) LadderAround around,
            @Parameter(description = "Rows per page, 20 by default and 100 at most")
            @RequestParam(required = false) Integer limit,
            @Parameter(description = "Opaque cursor from the previous response's previousCursor or nextCursor")
            @RequestParam(required = false) String cursor) {
        return ladderService.ladder(sport, scope, family, around, limit, cursor);
    }
}
