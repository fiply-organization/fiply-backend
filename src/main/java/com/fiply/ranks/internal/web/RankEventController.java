package com.fiply.ranks.internal.web;

import com.fiply.ranks.internal.RankEventService;
import com.fiply.ranks.internal.RankEventView;
import com.fiply.ranks.internal.RankSport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Rank")
@RestController
@RequestMapping("/api/me/rank/events")
@RequiredArgsConstructor
class RankEventController {

    private final RankEventService eventService;

    @Operation(summary = "Rank news I have not seen yet",
            description = "Oldest first: the first rank of a season, a move to another metal, and the end of an act "
                    + "or a season with the rank the player finished on. Works with push notifications off. Events "
                    + "start with the 2027 season; once shown, send the newest id to /seen.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping
    List<RankEventView> events(@Parameter(description = "Sport id; only \"football\" exists today")
                               @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return eventService.myUnseen(sport);
    }

    @Operation(summary = "Mark rank news as seen",
            description = "Marks every event of the player with an id up to upTo as seen, so they leave the list. "
                    + "Sending an id twice, or an older one, changes nothing.")
    @ApiResponse(responseCode = "204", description = "Marked")
    @ApiResponse(responseCode = "400", description = "upTo is missing")
    @PostMapping("/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void seen(@Valid @RequestBody SeenRequest request) {
        eventService.markSeen(request.upTo());
    }

    @Schema(name = "RankEventsSeenRequest", description = "The newest event the app has shown")
    record SeenRequest(
            @Schema(description = "Id of the newest event shown", example = "42")
            @NotNull(message = "upTo is required")
            Long upTo
    ) {
    }
}
