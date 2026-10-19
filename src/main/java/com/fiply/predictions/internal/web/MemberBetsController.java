package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.CompetitionFixture;
import com.fiply.predictions.internal.FixtureDays;
import com.fiply.predictions.internal.PredictionQueryService;
import com.fiply.predictions.internal.SeasonMarketRow;
import com.fiply.predictions.internal.SeasonMarketService;
import com.fiply.predictions.internal.SeasonMarketView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Tag(name = "Predictions", description = "Comparing yourself to somebody you play with.")
@RestController
@RequiredArgsConstructor
class MemberBetsController {

    private static final String GROUP = "The group the sheet was opened from. You and the other player must both "
            + "be in it, and only the competitions it tracks are shown";
    private static final String COMPETITION = "Narrow to one competition the group tracks, the group ranking's "
            + "filter. A competition the group does not track gives an empty answer";

    private static final String SPORT = "Sport id from GET /api/sports, for a sheet that shows one sport; "
            + "without it every sport the group tracks counts. Only \"football\" exists today";

    private static final String SEASON = "Season year of a season the group tracked, finished ones included, "
            + "as in GroupDetail.seasons; without it the competition's current season";

    private final PredictionQueryService queryService;
    private final SeasonMarketService marketService;

    @Operation(summary = "Compare bets with another player on one day",
            description = "The day's matches in the group's competitions that have kicked off and that the "
                    + "other player bet on, ordered by kickoff and then by fixture id; group them by competitionId. "
                    + "A match only you bet on is left out, so bets is never empty. Each row is the usual match "
                    + "card: prediction and bets are the other player's, viewerBets are yours and empty when you "
                    + "did not bet. A match shows up from kickoff, "
                    + "when betting has closed and nothing can be copied: until it is settled its bets read "
                    + "PENDING with outcome and points null. A match that has not kicked off never shows up, "
                    + "so today lists only what is already under way. Anybody you do not share the group with "
                    + "answers 404.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @ApiResponse(responseCode = "404", description = "Not a group of yours, or the other player is not in it")
    @GetMapping("/api/users/{userId}/fixtures")
    List<CompetitionFixture> comparedDay(
            @Parameter(description = "The other player") @PathVariable UUID userId,
            @Parameter(description = "Calendar day, ISO-8601 (yyyy-MM-dd)", example = "2026-07-06")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = GROUP) @RequestParam UUID groupId,
            @Parameter(description = COMPETITION) @RequestParam(required = false) Long leagueApiId,
            @Parameter(description = ZoneParameter.DESCRIPTION, example = ZoneParameter.EXAMPLE)
            @RequestParam(required = false) ZoneId zone,
            @Parameter(description = SPORT, example = Sports.FOOTBALL) @RequestParam(required = false) String sport) {
        if (sport != null) {
            Sports.requireKnown(sport);
        }
        return queryService.comparedDay(userId, date, groupId, leagueApiId, zone);
    }

    @Operation(summary = "Days of a month worth comparing with another player",
            description = "The days of the month that the day comparison above would list anything for, for "
                    + "the day strip and its calendar: a match of the group's competitions that has kicked off "
                    + "and that the other player bet on. Every marker has inMyGroups true and elsewhere "
                    + "false, because only the group's competitions count. Anybody you do not share the group "
                    + "with answers 404.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @ApiResponse(responseCode = "404", description = "Not a group of yours, or the other player is not in it")
    @GetMapping("/api/users/{userId}/fixtures/days")
    FixtureDays comparedDays(
            @Parameter(description = "The other player") @PathVariable UUID userId,
            @Parameter(description = "Month, ISO-8601 (yyyy-MM)", example = "2026-08")
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @Parameter(description = GROUP) @RequestParam UUID groupId,
            @Parameter(description = COMPETITION) @RequestParam(required = false) Long leagueApiId,
            @Parameter(description = ZoneParameter.DESCRIPTION, example = ZoneParameter.EXAMPLE)
            @RequestParam(required = false) ZoneId zone,
            @Parameter(description = SPORT, example = Sports.FOOTBALL) @RequestParam(required = false) String sport) {
        if (sport != null) {
            Sports.requireKnown(sport);
        }
        return queryService.comparedDays(userId, month, groupId, leagueApiId, zone);
    }

    @Operation(summary = "Another player's season-long tab",
            description = "The rows of GET /api/me/season-markets for the other player, one per competition "
                    + "the group tracks that has a current season: how many markets they picked and, once "
                    + "markets settle, their hits and points. With season, one row per competition the group "
                    + "tracked in that season year instead, finished seasons included. Anybody you do not share "
                    + "the group with answers 404.")
    @ApiResponse(responseCode = "404", description = "Not a group of yours, or the other player is not in it")
    @GetMapping("/api/users/{userId}/season-markets")
    List<SeasonMarketRow> memberCompetitions(
            @Parameter(description = "The other player") @PathVariable UUID userId,
            @Parameter(description = GROUP) @RequestParam UUID groupId,
            @Parameter(description = SEASON, example = "2025") @RequestParam(required = false) Integer season) {
        return marketService.memberCompetitions(userId, groupId, season);
    }

    @Operation(summary = "Another player's season markets of a competition",
            description = "GET /api/competitions/{competitionId}/season-markets as the other player sees it, "
                    + "with myPick being their pick. A pick is shown only once its market has closed, so "
                    + "nothing can be copied: an OPEN or UPCOMING market comes without myPick even when they "
                    + "picked it, while betsPlaced still counts it. distribution is always null here. Anybody "
                    + "you do not share the group with answers 404, and so does a competition the group does "
                    + "not track. With season it reads that season, finished ones included, as long as the group "
                    + "tracked it; every market of a finished season is closed, so their picks show. "
                    + "previousSeasonLabel and previousSeason are null for any season but the current one.")
    @ApiResponse(responseCode = "404", description = "Not a group of yours, the other player is not in it, or "
            + "the group does not track this competition, or did not track that season, or there is no such "
            + "season")
    @GetMapping("/api/competitions/{competitionId}/users/{userId}/season-markets")
    SeasonMarketView.Summary memberMarkets(
            @Parameter(description = "Competition apiId") @PathVariable long competitionId,
            @Parameter(description = "The other player") @PathVariable UUID userId,
            @Parameter(description = GROUP) @RequestParam UUID groupId,
            @Parameter(description = SEASON, example = "2025") @RequestParam(required = false) Integer season) {
        return marketService.memberMarkets(competitionId, userId, groupId, season);
    }
}
