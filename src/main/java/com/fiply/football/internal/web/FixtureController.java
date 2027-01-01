package com.fiply.football.internal.web;

import com.fiply.football.FixtureDetailView;
import com.fiply.football.FixtureEventInfo;
import com.fiply.football.FixtureForm;
import com.fiply.football.FixtureLineups;
import com.fiply.football.FixtureStatistics;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.internal.domain.SearchText;
import com.fiply.shared.game.BetType;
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

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@SecurityRequirements
@Tag(name = "Fixtures", description = "Match detail, squads and per-competition match lists for the prediction screens.")
@RestController
@RequestMapping("/api/fixtures")
@RequiredArgsConstructor
class FixtureController {

    private static final Map<String, Integer> POSITION_RANK = Map.of(
            "Attacker", 0,
            "Midfielder", 1,
            "Defender", 2,
            "Goalkeeper", 3
    );
    private static final int UNKNOWN_POSITION_RANK = 4;

    private static final Comparator<PlayerCandidate> CANDIDATE_ORDER =
            Comparator.comparingInt((PlayerCandidate candidate) ->
                            reported(candidate.seasonGoals()) + reported(candidate.seasonAssists())).reversed()
                    .thenComparingInt(candidate -> positionRank(candidate.position()))
                    .thenComparing(PlayerCandidate::shirtNumber, Comparator.nullsLast(Comparator.naturalOrder()));

    private static final Comparator<PlayerCandidate> ASSIST_ORDER =
            Comparator.comparingInt((PlayerCandidate candidate) -> reported(candidate.seasonAssists())).reversed()
                    .thenComparing(CANDIDATE_ORDER);

    private static int positionRank(String position) {
        return position == null ? UNKNOWN_POSITION_RANK : POSITION_RANK.getOrDefault(position, UNKNOWN_POSITION_RANK);
    }

    private static int reported(Integer value) {
        return value == null ? 0 : value;
    }

    private final FootballApi footballApi;

    @Operation(summary = "Fixture detail",
            description = "Match card data plus lockTime (equal to kickoff) for the prediction screen.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @GetMapping("/{id}")
    FixtureDetailView fixture(@Parameter(description = "Fixture apiId") @PathVariable long id) {
        return footballApi.fixture(id)
                .map(FixtureDetailView::from)
                .orElseThrow(() -> new FixtureNotFoundException(id));
    }

    @Operation(summary = "Squad candidates for scorer/assist bets",
            description = "Players of both teams ranked as quick-pick candidates: by season goals + assists (from our own events), then position (ATT→MID→DEF→GK), then shirt number. "
                    + "With market=ASSIST the list is ranked by season assists first, then by goals + assists. "
                    + "The order is the server's: the first three are the card's quick picks. The optional search "
                    + "narrows the list by name, ignoring case and accents.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @EdgeCached
    @GetMapping("/{id}/players")
    List<PlayerCandidate> players(@Parameter(description = "Fixture apiId") @PathVariable long id,
                                  @Parameter(description = "Name fragment, matched ignoring case and accents, "
                                          + "so \"lodz\" finds \"Łódź\". Without it both squads arrive whole")
                                  @RequestParam(required = false) String search,
                                  @Parameter(description = "SCORER (the default) ranks by season goals plus "
                                          + "assists, ASSIST ranks by season assists first. EXACT_SCORE and CARDS "
                                          + "rank like SCORER")
                                  @RequestParam(required = false) BetType market) {
        String needle = SearchText.fold(search);
        return footballApi.fixtureSquads(id).orElseThrow(() -> new FixtureNotFoundException(id)).stream()
                .filter(candidate -> candidate.name() != null && SearchText.fold(candidate.name()).contains(needle))
                .sorted(market == BetType.ASSIST ? ASSIST_ORDER : CANDIDATE_ORDER)
                .toList();
    }

    @Operation(summary = "Squad candidates for both player bets in one read",
            description = "Both squads once, with the scorer and the assist ranking as lists of apiIds, so the "
                    + "match screen needs one request instead of /players for each market. Ranking and fields are "
                    + "those of /players; searching and filtering by team are left to the client, which holds the "
                    + "whole list.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @EdgeCached
    @GetMapping("/{id}/candidates")
    MatchCandidates candidates(@Parameter(description = "Fixture apiId") @PathVariable long id) {
        List<PlayerCandidate> squads = footballApi.fixtureSquads(id)
                .orElseThrow(() -> new FixtureNotFoundException(id)).stream()
                .filter(candidate -> candidate.name() != null)
                .toList();
        List<PlayerCandidate> scorers = squads.stream().sorted(CANDIDATE_ORDER).toList();
        return new MatchCandidates(scorers, apiIds(scorers), apiIds(squads.stream().sorted(ASSIST_ORDER).toList()));
    }

    private static List<Long> apiIds(List<PlayerCandidate> players) {
        return players.stream().map(PlayerCandidate::apiId).toList();
    }

    @Operation(summary = "Match line-ups",
            description = "Starting elevens, substitutes, formation and coach of both teams, with each player's "
                    + "season goals and assists. Providers publish line-ups about an hour before kickoff: until then "
                    + "this returns 200 with available=false and empty squads, never 404.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @EdgeCached
    @GetMapping("/{id}/lineups")
    FixtureLineups lineups(@Parameter(description = "Fixture apiId") @PathVariable long id) {
        return footballApi.fixtureLineups(id).orElseThrow(() -> new FixtureNotFoundException(id));
    }

    @Operation(summary = "Match statistics",
            description = "Possession, shots, cards and the rest per team. Providers publish them once the "
                    + "match kicks off: until then this returns 200 with available=false and empty numbers, "
                    + "never 404. Individual fields are null when the provider does not report them, "
                    + "which is the normal case for expectedGoals outside the top competitions.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @EdgeCached
    @GetMapping("/{id}/stats")
    FixtureStatistics stats(@Parameter(description = "Fixture apiId") @PathVariable long id) {
        return footballApi.fixtureStatistics(id).orElseThrow(() -> new FixtureNotFoundException(id));
    }

    @Operation(summary = "Match form",
            description = "Recent results of both teams, their head to head and the provider's pre-match "
                    + "comparison. Recent results come from matches we have synced, so they can be shorter "
                    + "than five early on. The optional competition narrows the recent results to one "
                    + "competition, matching the tabs on the form screen.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @EdgeCached
    @GetMapping("/{id}/form")
    FixtureForm form(@Parameter(description = "Fixture apiId") @PathVariable long id,
                     @Parameter(description = "Competition apiId to narrow the recent results, one of "
                             + "availableCompetitions; any other value is ignored")
                     @RequestParam(required = false) Long competition) {
        FixtureForm form = footballApi.fixtureForm(id, null).orElseThrow(() -> new FixtureNotFoundException(id));
        if (competition == null || form.availableCompetitions().stream().noneMatch(ref -> ref.apiId() == competition)) {
            return form;
        }
        return footballApi.fixtureForm(id, competition).orElseThrow(() -> new FixtureNotFoundException(id));
    }

    @Operation(summary = "Match timeline",
            description = "Goals, cards and substitutions of the match, ordered by minute. Empty until the match kicks off.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @GetMapping("/{id}/events")
    List<FixtureEventInfo> events(@Parameter(description = "Fixture apiId") @PathVariable long id) {
        return footballApi.fixtureEvents(id).orElseThrow(() -> new FixtureNotFoundException(id));
    }
}
