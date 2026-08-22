package com.typer.ranks.internal.web;

import com.typer.ranks.internal.RankHistoryEntry;
import com.typer.ranks.internal.RankService;
import com.typer.ranks.internal.RankView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Rank", description = "Where the player stands on the ladder and how they got there. The tier "
        + "comes from recent form, not from the lifetime total, so it can fall as well as rise.")
@RestController
@RequestMapping("/api/me/rank")
@RequiredArgsConstructor
class RankController {

    private final RankService rankService;

    @Operation(summary = "My rank",
            description = "A player stays unranked until enough bets have been settled; until then progress "
                    + "counts settled bets towards that minimum rather than points inside a tier.")
    @GetMapping
    RankView rank() {
        return rankService.myRank();
    }

    @Operation(summary = "How my rank changed over time",
            description = "Newest first, one row per tier change in either direction. Matches that left the "
                    + "tier alone are not recorded, so the list reads as the climb itself.")
    @GetMapping("/history")
    List<RankHistoryEntry> history() {
        return rankService.myHistory();
    }
}
