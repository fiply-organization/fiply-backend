package com.typer.football.internal.web;

import com.typer.football.BracketView;
import com.typer.football.CompetitionLeaders;
import com.typer.football.FootballApi;
import com.typer.football.PlayerCandidate;
import com.typer.football.StandingRow;
import com.typer.football.TeamCandidate;
import com.typer.shared.game.SeasonMarketType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SecurityRequirements
@Tag(name = "Competitions", description = "Per-competition counters, tables and season data.")
@RestController
@RequestMapping("/api/competitions")
@RequiredArgsConstructor
class CompetitionController {

    private final FootballApi footballApi;

    @Operation(summary = "Competition table",
            description = "Standings of the current season, ordered by group and rank. "
                    + "Empty list when the competition has no table yet (cup stage, season not started).")
    @EdgeCached
    @GetMapping("/{id}/standings")
    List<StandingRow> standings(@Parameter(description = "Competition apiId") @PathVariable long id) {
        return footballApi.standings(id);
    }

    @Operation(summary = "Knockout bracket",
            description = "The whole knockout phase of the current season in one response: rounds earliest "
                    + "first, the ties in each, and for every tie the legs, the aggregate score and who went "
                    + "through. Ties also carry the ids of the previous round's ties that feed them, which "
                    + "is what a tree draws its lines from. Rounds appear only once their fixtures exist, so "
                    + "a cup that draws one round at a time simply ends here. Empty rounds when the "
                    + "competition plays no knockout at all.")
    @EdgeCached
    @GetMapping("/{id}/bracket")
    BracketView bracket(@Parameter(description = "Competition apiId") @PathVariable long id) {
        return footballApi.bracket(id);
    }

    @Operation(summary = "Season leaderboards",
            description = "Top scorers, top assists and clean sheets by goalkeepers and defenders, "
                    + "five rows each. Clean sheets are counted from our own line-ups, so they only "
                    + "cover matches played since we started collecting them.")
    @EdgeCached
    @GetMapping("/{id}/leaders")
    CompetitionLeaders leaders(@Parameter(description = "Competition apiId") @PathVariable long id) {
        return footballApi.competitionLeaders(id);
    }

    @Operation(summary = "Player picker for the competition",
            description = "Players of the current season for season-long markets, capped at 50 rows. Without "
                    + "a search this doubles as the suggested list: the first seven are \"Proponowane\". Name "
                    + "the market to get the candidates it is about: TOP_SCORER ranks by goals, TOP_ASSISTS by "
                    + "assists, and the two clean-sheet markets list only goalkeepers or only defenders, ranked "
                    + "by clean sheets. Without a market the list ranks by goals and assists together, across "
                    + "every position. Once we hold the previous season or edition, the ranking uses its numbers "
                    + "(picks close before the new season has any), players without them last, and every row "
                    + "carries them in previousSeason for the picker's line.")
    @ApiResponse(responseCode = "400", description = "The market is a team market, which has no player candidates")
    @GetMapping("/{id}/players")
    List<PlayerCandidate> players(@Parameter(description = "Competition apiId") @PathVariable long id,
                                  @Parameter(description = "Name fragment, matched ignoring case and accents, so \"lodz\" finds \"Łódź\"")
                                  @RequestParam(required = false) String search,
                                  @Parameter(description = "Player market the picker is for")
                                  @RequestParam(required = false) SeasonMarketType market) {
        if (market != null && market.candidate() != SeasonMarketType.Candidate.PLAYER) {
            throw new NotAPlayerMarketException(market);
        }
        return footballApi.competitionPlayers(id, search, market);
    }

    @Operation(summary = "Team picker for the competition",
            description = "Teams playing the current season of the competition. Each row carries its position in "
                    + "the current table, null for competitions without one (cups), and, once we hold the "
                    + "previous season or edition, how it did there. With the previous season the order follows "
                    + "it and the market: best first for COMPETITION_WINNER, RUNNER_UP and LEAGUE_PHASE_WINNER "
                    + "(a league by its table, a cup or tournament by the final, then the stage reached), "
                    + "newcomers last; worst first for WORST_RELEGATED and LEAGUE_PHASE_LAST, newcomers first. "
                    + "The league-phase markets go by the previous league-phase place. Without a previous season "
                    + "the list is ordered by name.")
    @ApiResponse(responseCode = "400", description = "The market is a player market, which has no team candidates")
    @GetMapping("/{id}/teams")
    List<TeamCandidate> teams(@Parameter(description = "Competition apiId") @PathVariable long id,
                              @Parameter(description = "Name fragment, matched ignoring case and accents, so \"lodz\" finds \"Łódź\"")
                              @RequestParam(required = false) String search,
                              @Parameter(description = "Team market the picker is for; decides the order")
                              @RequestParam(required = false) SeasonMarketType market) {
        if (market != null && market.candidate() != SeasonMarketType.Candidate.TEAM) {
            throw new NotATeamMarketException(market);
        }
        return footballApi.competitionTeams(id, search, market);
    }
}
