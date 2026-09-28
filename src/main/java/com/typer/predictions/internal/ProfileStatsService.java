package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.GroupedTally;
import com.typer.predictions.internal.domain.PredictionTally;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.CompetitionPort.CompetitionRef;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.GroupContextPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProfileStatsService {

    private final UserPredictionRepository repository;
    private final CompetitionPort competitionPort;
    private final CurrentUserPort currentUserPort;
    private final GroupContextPort groupContextPort;

    @Transactional(readOnly = true)
    public ProfileStats stats() {
        return statsFor(currentUserPort.currentUserId());
    }

    @Transactional(readOnly = true)
    public ProfileStats statsOf(UUID playerId) {
        requireVisible(playerId);
        return statsFor(playerId);
    }

    @Transactional(readOnly = true)
    public List<CompetitionAccuracy> competitionAccuracy() {
        return competitionAccuracyFor(currentUserPort.currentUserId());
    }

    @Transactional(readOnly = true)
    public List<CompetitionAccuracy> competitionAccuracyOf(UUID playerId) {
        requireVisible(playerId);
        return competitionAccuracyFor(playerId);
    }

    private void requireVisible(UUID playerId) {
        UUID viewerId = currentUserPort.currentUserId();
        if (!viewerId.equals(playerId) && !groupContextPort.groupPeers(viewerId).contains(playerId)) {
            throw new UserNotVisibleException(playerId);
        }
    }

    private ProfileStats statsFor(UUID userId) {
        PredictionTally tally = repository.tallyByUser(userId);
        return new ProfileStats(tally.settled(), accuracy(tally.won(), tally.settled()), tally.points());
    }

    private List<CompetitionAccuracy> competitionAccuracyFor(UUID userId) {
        Map<Long, Hits> byCompetition = new HashMap<>();
        collect(repository.tallyByFixtureCompetition(userId), byCompetition);
        collect(repository.tallyByLeague(userId), byCompetition);

        Map<Long, CompetitionRef> catalog = competitionPort.competitions().stream()
                .collect(Collectors.toMap(CompetitionRef::apiId, Function.identity(), (first, second) -> first));
        return byCompetition.entrySet().stream()
                .filter(entry -> entry.getValue().settled() > 0 && catalog.containsKey(entry.getKey()))
                .map(entry -> row(catalog.get(entry.getKey()), entry.getValue()))
                .sorted(Comparator.comparingDouble(CompetitionAccuracy::accuracy).reversed()
                        .thenComparing(Comparator.comparingLong(CompetitionAccuracy::predictions).reversed())
                        .thenComparing(CompetitionAccuracy::name))
                .toList();
    }

    private static void collect(List<GroupedTally> tallies, Map<Long, Hits> byCompetition) {
        tallies.forEach(tally -> byCompetition.merge(tally.key(), Hits.of(tally), Hits::plus));
    }

    private static CompetitionAccuracy row(CompetitionRef competition, Hits hits) {
        return new CompetitionAccuracy(competition.apiId(), competition.name(), competition.logo(),
                (double) hits.won() / hits.settled(), hits.settled(), hits.points());
    }

    private static Double accuracy(long won, long settled) {
        return settled == 0 ? null : (double) won / settled;
    }

    private record Hits(long settled, long won, long points) {

        static Hits of(GroupedTally tally) {
            return new Hits(tally.settled(), tally.won(), tally.points());
        }

        Hits plus(Hits other) {
            return new Hits(settled + other.settled, won + other.won, points + other.points);
        }
    }
}
