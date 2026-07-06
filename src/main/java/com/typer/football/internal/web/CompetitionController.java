package com.typer.football.internal.web;

import com.typer.football.CompetitionDayCount;
import com.typer.football.FootballApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Competitions", description = "Per-competition counters for the navigation accordion.")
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
}
