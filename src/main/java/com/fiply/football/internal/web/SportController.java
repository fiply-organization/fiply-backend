package com.fiply.football.internal.web;

import com.fiply.football.CompetitionInfo;
import com.fiply.football.FootballApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SecurityRequirements
@Tag(name = "Sports", description = "Sport catalog and the competitions available for a sport.")
@RestController
@RequestMapping("/api/sports")
@RequiredArgsConstructor
class SportController {

    private static final String FOOTBALL_ID = "football";

    private static final List<SportView> SPORTS = List.of(
            new SportView(FOOTBALL_ID, "Football", "sport", true, 1)
    );

    private final FootballApi footballApi;

    @Operation(summary = "List sports", description = "Available sports for the prediction game. Currently only football is active.")
    @GetMapping
    List<SportView> sports() {
        return SPORTS;
    }

    @Operation(summary = "Sports with their competitions",
            description = "GET /api/sports with every sport's GET /api/sports/{id}/competitions inside, so a screen "
                    + "that needs the whole catalogue reads it at once instead of one sport after another.")
    @GetMapping("/catalogue")
    List<SportCatalogueView> catalogue() {
        return SPORTS.stream()
                .map(sport -> new SportCatalogueView(sport.id(), sport.name(), sport.category(), sport.available(),
                        sport.order(), FOOTBALL_ID.equals(sport.id()) ? footballApi.competitions() : List.of()))
                .toList();
    }

    @Operation(summary = "List competitions of a sport",
            description = "Leagues and cups for the given sport, ordered by country and name.")
    @ApiResponse(responseCode = "404", description = "Unknown sport id")
    @GetMapping("/{id}/competitions")
    List<CompetitionInfo> competitions(@Parameter(description = "Sport id, e.g. \"football\"") @PathVariable String id) {
        if (!FOOTBALL_ID.equals(id)) {
            throw new SportNotFoundException(id);
        }
        return footballApi.competitions();
    }
}
