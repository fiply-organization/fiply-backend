package com.typer.predictions.internal.web;

import com.typer.predictions.internal.FixtureDays;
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

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;

@Tag(name = "Fixtures")
@RestController
@RequestMapping("/api/me/fixtures/days")
@RequiredArgsConstructor
class FixtureDaysController {

    private final PredictionQueryService queryService;

    @Operation(summary = "Days of a month that have fixtures",
            description = "Feeds the calendar sheet, which greys out days with nothing on them. Without this "
                    + "a client would have to ask for the fixture list once per day of the month. The same "
                    + "status and group filter as the fixture list applies, so a day whose only matches are "
                    + "filtered out counts as empty. Days are calendar days in the zone the phone sends, the "
                    + "server's zone without one.")
    @GetMapping
    FixtureDays days(
            @Parameter(description = "Month, ISO-8601 (yyyy-MM)", example = "2026-08")
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @Parameter(description = "Lifecycle filter: ALL, TO_PREDICT, LIVE, PLACED, RESOLVED (default ALL)")
            @RequestParam(required = false) FixtureFilter status,
            @Parameter(description = "Restrict to competitions tracked by this group of the user")
            @RequestParam(required = false) UUID groupId,
            @Parameter(description = ZoneParameter.DESCRIPTION, example = ZoneParameter.EXAMPLE)
            @RequestParam(required = false) ZoneId zone) {
        return new FixtureDays(month.toString(), queryService.fixtureDays(month, status, groupId, zone));
    }
}
