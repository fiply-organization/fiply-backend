package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionFixture;
import com.typer.predictions.internal.FixtureFilter;
import com.typer.predictions.internal.PredictionQueryService;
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
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Tag(name = "Fixtures")
@RestController
@RequestMapping("/api/competitions/{competitionId}/fixtures")
@RequiredArgsConstructor
class CompetitionFixturesController {

    private final PredictionQueryService queryService;

    @Operation(summary = "List a competition's fixtures for a day",
            description = "Match cards for a competition on a calendar day, each with the user's prediction summary, "
                    + "ordered by kickoff and then by fixture id; show them in the order they arrive. Filter by "
                    + "the caller's bets and optionally restrict to fixtures tracked by one of the user's groups.")
    @GetMapping
    List<CompetitionFixture> fixtures(
            @Parameter(description = "Competition apiId") @PathVariable long competitionId,
            @Parameter(description = "Calendar day, ISO-8601 (yyyy-MM-dd)", example = "2026-07-06")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = FixtureFilterParameter.DESCRIPTION)
            @RequestParam(required = false) FixtureFilter status,
            @Parameter(description = "Restrict to fixtures tracked by this group of the user")
            @RequestParam(required = false) UUID groupId,
            @Parameter(description = ZoneParameter.DESCRIPTION, example = ZoneParameter.EXAMPLE)
            @RequestParam(required = false) ZoneId zone) {
        return queryService.competitionFixtures(competitionId, date, status, groupId, zone);
    }
}
