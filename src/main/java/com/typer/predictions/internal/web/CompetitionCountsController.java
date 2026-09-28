package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionDayCount;
import com.typer.predictions.internal.FixtureFilter;
import com.typer.predictions.internal.PredictionQueryService;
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
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Tag(name = "Competitions")
@RestController
@RequestMapping("/api/competitions/counts")
@RequiredArgsConstructor
class CompetitionCountsController {

    private final PredictionQueryService queryService;

    @Operation(summary = "Match counts per competition for a day",
            description = "Number of fixtures per competition kicking off on the given calendar day, interpreted "
                    + "in the zone the phone sends (the server's zone without one). The counters honour the same list filter "
                    + "as the fixture list, so the accordion header agrees with what it expands to. Competitions "
                    + "with no matching fixture are omitted.")
    @GetMapping
    List<CompetitionDayCount> counts(
            @Parameter(description = "Calendar day, ISO-8601 (yyyy-MM-dd)", example = "2026-07-06")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "Lifecycle filter: ALL, TO_PREDICT, LIVE, PLACED, RESOLVED (default ALL)")
            @RequestParam(required = false) FixtureFilter status,
            @Parameter(description = "Restrict to competitions tracked by this group of the user")
            @RequestParam(required = false) UUID groupId,
            @Parameter(description = ZoneParameter.DESCRIPTION, example = ZoneParameter.EXAMPLE)
            @RequestParam(required = false) ZoneId zone) {
        return queryService.competitionCounts(date, status, groupId, zone);
    }
}
