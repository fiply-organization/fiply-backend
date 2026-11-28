package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.SeasonMarketResultRepository;
import com.fiply.predictions.internal.domain.SeasonMarketVoidRepository;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import com.fiply.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeasonPredictionCommandService {

    private static final List<Set<SeasonMarketType>> ONE_TEAM_EACH = List.of(
            EnumSet.of(SeasonMarketType.COMPETITION_WINNER, SeasonMarketType.RUNNER_UP,
                    SeasonMarketType.WORST_RELEGATED),
            EnumSet.of(SeasonMarketType.LEAGUE_PHASE_WINNER, SeasonMarketType.LEAGUE_PHASE_LAST));

    private final UserPredictionRepository repository;
    private final SeasonMarketResultRepository resultRepository;
    private final SeasonMarketVoidRepository voidRepository;
    private final CompetitionPort competitionPort;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectoryPort;
    private final Clock clock;
    private final SeasonMarketUnlock unlock;

    @Transactional
    public SeasonPicksSummary savePicks(long leagueApiId, SaveSeasonPicksCommand command) {
        UUID caller = currentUserPort.currentUserId();
        if (!userDirectoryPort.hasChosenNickname(caller)) {
            throw new NicknameRequiredException(caller);
        }
        CompetitionPort.SeasonView season = competitionPort.currentSeason(leagueApiId)
                .orElseThrow(() -> new CompetitionNotFoundException(leagueApiId));
        if (command.picks() == null || command.picks().isEmpty()) {
            throw new InvalidPredictionException("At least one pick is required; an empty list never clears picks");
        }
        Set<SeasonMarketType> offered = offeredTypes(season);

        Set<SeasonMarketType> resolved = resolvedTypes(leagueApiId, season);
        Lateness lateness = new Lateness(leagueApiId, season);
        Set<SeasonMarketType> seen = new HashSet<>();
        for (SaveSeasonPicksCommand.Pick pick : command.picks()) {
            validate(pick, offered, seen, season, resolved, lateness);
        }
        UUID userId = currentUserPort.currentUserId();
        Map<SeasonMarketType, UserPrediction> existing = new EnumMap<>(SeasonMarketType.class);
        repository.findByUserIdAndLeagueApiIdAndSeasonYear(userId, leagueApiId, season.year())
                .forEach(prediction -> existing.put(prediction.getMarketType(), prediction));
        validateNoContradiction(afterSaving(existing, command.picks()));
        validateCandidates(leagueApiId, command.picks());

        for (SaveSeasonPicksCommand.Pick pick : command.picks()) {
            upsert(existing, userId, leagueApiId, season.year(), pick);
        }

        Set<SeasonMarketType> picked = EnumSet.copyOf(existing.keySet());
        return new SeasonPicksSummary(leagueApiId, season.year(), season.label(), picked.size(),
                countableTotal(season, offered, resolved));
    }

    private static List<SaveSeasonPicksCommand.Pick> afterSaving(Map<SeasonMarketType, UserPrediction> existing,
                                                                 List<SaveSeasonPicksCommand.Pick> picks) {
        Map<SeasonMarketType, SaveSeasonPicksCommand.Pick> merged = new EnumMap<>(SeasonMarketType.class);
        existing.forEach((type, prediction) -> merged.put(type, new SaveSeasonPicksCommand.Pick(
                type, prediction.getPredictedTeamApiId(), prediction.getPredictedPlayerApiId())));
        picks.forEach(pick -> merged.put(pick.type(), pick));
        return List.copyOf(merged.values());
    }

    private Set<SeasonMarketType> resolvedTypes(long leagueApiId, CompetitionPort.SeasonView season) {
        Set<SeasonMarketType> resolved = EnumSet.noneOf(SeasonMarketType.class);
        resultRepository.findByLeagueApiIdAndSeasonYear(leagueApiId, season.year())
                .forEach(result -> resolved.add(result.getMarketType()));
        voidRepository.findByLeagueApiIdAndSeasonYear(leagueApiId, season.year())
                .forEach(marker -> resolved.add(marker.getMarketType()));
        return resolved;
    }

    private int countableTotal(CompetitionPort.SeasonView season, Set<SeasonMarketType> offered,
                               Set<SeasonMarketType> resolved) {
        return (int) offered.stream()
                .filter(type -> SeasonMarketAvailability.countsTowardsTotal(type, season, resolved))
                .count();
    }

    private boolean pastDeadline(SeasonMarketType type, CompetitionPort.SeasonView season) {
        OffsetDateTime deadline = SeasonMarketAvailability.deadlineFor(type, season);
        return deadline != null && !OffsetDateTime.now(clock).isBefore(deadline);
    }

    private final class Lateness {

        private final long leagueApiId;
        private final CompetitionPort.SeasonView season;
        private Boolean allowed;

        private Lateness(long leagueApiId, CompetitionPort.SeasonView season) {
            this.leagueApiId = leagueApiId;
            this.season = season;
        }

        boolean allowed() {
            if (allowed == null) {
                allowed = unlock.isOn()
                        && competitionPort.finishedSeasonOutcome(leagueApiId, season.year()).isEmpty();
            }
            return allowed;
        }
    }

    private Set<SeasonMarketType> offeredTypes(CompetitionPort.SeasonView season) {
        Set<SeasonMarketType> offered = java.util.EnumSet.noneOf(SeasonMarketType.class);
        offered.addAll(SeasonMarketAvailability.offeredFor(season));
        return offered;
    }

    private void validate(SaveSeasonPicksCommand.Pick pick, Set<SeasonMarketType> offered,
                          Set<SeasonMarketType> seen, CompetitionPort.SeasonView season,
                          Set<SeasonMarketType> resolved, Lateness lateness) {
        if (pick.type() == null) {
            throw new InvalidPredictionException("Each pick needs a market type");
        }
        if (!offered.contains(pick.type())) {
            throw new InvalidPredictionException("Market " + pick.type() + " is not offered for this competition");
        }
        if (!seen.add(pick.type())) {
            throw new InvalidPredictionException("Market " + pick.type() + " appears twice in the same request");
        }
        if (SeasonMarketAvailability.opensLater(pick.type(), season)) {
            throw new SeasonMarketNotOpenException(pick.type());
        }
        if (resolved.contains(pick.type())
                || pastDeadline(pick.type(), season) && !lateness.allowed()) {
            throw new SeasonMarketClosedException(pick.type(),
                    SeasonMarketAvailability.deadlineFor(pick.type(), season));
        }
        boolean team = pick.type().candidate() == SeasonMarketType.Candidate.TEAM;
        if (team && pick.teamApiId() == null) {
            throw new InvalidPredictionException("Market " + pick.type() + " needs a team");
        }
        if (!team && pick.playerApiId() == null) {
            throw new InvalidPredictionException("Market " + pick.type() + " needs a player");
        }
    }

    private static void validateNoContradiction(List<SaveSeasonPicksCommand.Pick> picks) {
        for (Set<SeasonMarketType> group : ONE_TEAM_EACH) {
            Map<Long, SeasonMarketType> namedBy = new HashMap<>();
            for (SaveSeasonPicksCommand.Pick pick : picks) {
                if (!group.contains(pick.type()) || pick.teamApiId() == null) {
                    continue;
                }
                SeasonMarketType clash = namedBy.putIfAbsent(pick.teamApiId(), pick.type());
                if (clash != null) {
                    throw new ContradictoryPicksException("Markets " + clash + " and " + pick.type()
                            + " cannot both name team " + pick.teamApiId());
                }
            }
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
            existing.put(pick.type(), repository.save(team
                    ? UserPrediction.seasonTeamPick(userId, leagueApiId, seasonYear, pick.type(), pick.teamApiId())
                    : UserPrediction.seasonPlayerPick(userId, leagueApiId, seasonYear, pick.type(), pick.playerApiId())));
            return;
        }
        if (team) {
            current.updateTeam(pick.teamApiId());
        } else {
            current.updatePlayer(pick.playerApiId());
        }
    }

}
