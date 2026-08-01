package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeasonPredictionCommandService {

    private final UserPredictionRepository repository;
    private final CompetitionPort competitionPort;
    private final CurrentUserPort currentUserPort;
    private final Clock clock;

    @Transactional
    public SeasonPicksSummary savePicks(long leagueApiId, SaveSeasonPicksCommand command) {
        CompetitionPort.SeasonView season = competitionPort.currentSeason(leagueApiId)
                .orElseThrow(() -> new CompetitionNotFoundException(leagueApiId));
        if (command.picks() == null || command.picks().isEmpty()) {
            throw new InvalidPredictionException("At least one pick is required; an empty list never clears picks");
        }
        Set<SeasonMarketType> offered = offeredTypes(season);
        boolean closed = season.firstKickoff() != null && !OffsetDateTime.now(clock).isBefore(season.firstKickoff());

        Set<SeasonMarketType> seen = new HashSet<>();
        for (SaveSeasonPicksCommand.Pick pick : command.picks()) {
            validate(pick, offered, seen, closed);
        }
        validateCandidates(leagueApiId, command.picks());

        UUID userId = currentUserPort.currentUserId();
        Map<SeasonMarketType, UserPrediction> existing = new EnumMap<>(SeasonMarketType.class);
        repository.findByUserIdAndLeagueApiIdAndSeasonYear(userId, leagueApiId, season.year())
                .forEach(prediction -> existing.put(prediction.getMarketType(), prediction));

        for (SaveSeasonPicksCommand.Pick pick : command.picks()) {
            upsert(existing, userId, leagueApiId, season.year(), pick);
        }
        removeOmitted(existing, seen);

        return new SeasonPicksSummary(leagueApiId, season.year(), season.label(), seen.size(), offered.size());
    }

    private Set<SeasonMarketType> offeredTypes(CompetitionPort.SeasonView season) {
        Set<SeasonMarketType> offered = java.util.EnumSet.noneOf(SeasonMarketType.class);
        for (SeasonMarketType type : SeasonMarketType.values()) {
            if (season.hasStandings() || !type.resolvedFromStandings()) {
                offered.add(type);
            }
        }
        return offered;
    }

    private void validate(SaveSeasonPicksCommand.Pick pick, Set<SeasonMarketType> offered,
                          Set<SeasonMarketType> seen, boolean closed) {
        if (pick.type() == null) {
            throw new InvalidPredictionException("Each pick needs a market type");
        }
        if (!offered.contains(pick.type())) {
            throw new InvalidPredictionException("Market " + pick.type() + " is not offered for this competition");
        }
        if (!seen.add(pick.type())) {
            throw new InvalidPredictionException("Market " + pick.type() + " appears twice in the same request");
        }
        if (closed) {
            throw new SeasonMarketClosedException(pick.type());
        }
        boolean team = pick.type().candidate() == SeasonMarketType.Candidate.TEAM;
        if (team && pick.teamApiId() == null) {
            throw new InvalidPredictionException("Market " + pick.type() + " needs a team");
        }
        if (!team && pick.playerApiId() == null) {
            throw new InvalidPredictionException("Market " + pick.type() + " needs a player");
        }
    }

    private void validateCandidates(long leagueApiId, List<SaveSeasonPicksCommand.Pick> picks) {
        boolean anyTeam = picks.stream().anyMatch(pick -> pick.teamApiId() != null);
        boolean anyPlayer = picks.stream().anyMatch(pick -> pick.playerApiId() != null);
        Set<Long> teams = anyTeam ? competitionPort.seasonTeamApiIds(leagueApiId) : Set.of();
        Set<Long> players = anyPlayer ? competitionPort.seasonPlayerApiIds(leagueApiId) : Set.of();
        for (SaveSeasonPicksCommand.Pick pick : picks) {
            if (pick.teamApiId() != null && !teams.contains(pick.teamApiId())) {
                throw new InvalidPredictionException("Team " + pick.teamApiId() + " does not play this season");
            }
            if (pick.playerApiId() != null && !players.contains(pick.playerApiId())) {
                throw new InvalidPredictionException("Player " + pick.playerApiId() + " does not play this season");
            }
        }
    }

    private void upsert(Map<SeasonMarketType, UserPrediction> existing, UUID userId, long leagueApiId,
                        int seasonYear, SaveSeasonPicksCommand.Pick pick) {
        UserPrediction current = existing.get(pick.type());
        boolean team = pick.type().candidate() == SeasonMarketType.Candidate.TEAM;
        if (current == null) {
            repository.save(team
                    ? UserPrediction.seasonTeamPick(userId, leagueApiId, seasonYear, pick.type(), pick.teamApiId())
                    : UserPrediction.seasonPlayerPick(userId, leagueApiId, seasonYear, pick.type(), pick.playerApiId()));
            return;
        }
        if (team) {
            current.updateTeam(pick.teamApiId());
        } else {
            current.updatePlayer(pick.playerApiId());
        }
    }

    private void removeOmitted(Map<SeasonMarketType, UserPrediction> existing, Set<SeasonMarketType> seen) {
        existing.entrySet().stream()
                .filter(entry -> !seen.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .forEach(repository::delete);
    }
}
