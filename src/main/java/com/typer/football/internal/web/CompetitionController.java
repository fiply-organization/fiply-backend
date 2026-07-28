package com.typer.football.internal.web;

import com.typer.football.CompetitionDayCount;
import com.typer.football.CompetitionLeaders;
import com.typer.football.FootballApi;
import com.typer.football.PlayerCandidate;
import com.typer.football.StandingRow;
import com.typer.football.TeamInfo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Competitions", description = "Per-competition counters, tables and season data.")
@RestController
@RequestMapping("/api/competitions")
@RequiredArgsConstructor
class CompetitionController {

    private final FootballApi footballApi;

    @Operation(summary = "Match counts per competition for a day",
            description = "Number of fixtures per competition kicking off on the given calendar day, interpreted in the app display zone (default Europe/Warsaw).")
    @GetMapping("/counts")
    List<CompetitionDayCount> counts(
            @Parameter(description = "Calendar day, ISO-8601 (yyyy-MM-dd)", example = "2026-07-06")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return footballApi.fixtureCounts(date);
    }

    @Operation(summary = "Competition table",
            description = "Standings of the current season, ordered by group and rank. "
                    + "Empty list when the competition has no table yet (cup stage, season not started).")
    @GetMapping("/{id}/standings")
    List<StandingRow> standings(@Parameter(description = "Competition apiId") @PathVariable long id) {
        return footballApi.standings(id);
    }

    @Operation(summary = "Season leaderboards",
            description = "Top scorers, top assists and clean sheets by goalkeepers and defenders, "
                    + "five rows each. Clean sheets are counted from our own line-ups, so they only "
                    + "cover matches played since we started collecting them.")
    @GetMapping("/{id}/leaders")
    CompetitionLeaders leaders(@Parameter(description = "Competition apiId") @PathVariable long id) {
        return footballApi.competitionLeaders(id);
    }

    @Operation(summary = "Player picker for the competition",
            description = "Players of the current season for season-long markets, most productive first, "
                    + "capped at 50 rows. Without a search this doubles as the suggested list.")
    @GetMapping("/{id}/players")
    List<PlayerCandidate> players(@Parameter(description = "Competition apiId") @PathVariable long id,
                                  @Parameter(description = "Case-insensitive name fragment")
                                  @RequestParam(required = false) String search) {
        return footballApi.competitionPlayers(id, search);
    }

    @Operation(summary = "Team picker for the competition",
            description = "Teams playing the current season of the competition, ordered by name.")
    @GetMapping("/{id}/teams")
    List<TeamInfo> teams(@Parameter(description = "Competition apiId") @PathVariable long id,
                         @Parameter(description = "Case-insensitive name fragment")
                         @RequestParam(required = false) String search) {
        return footballApi.competitionTeams(id, search);
    }
}
