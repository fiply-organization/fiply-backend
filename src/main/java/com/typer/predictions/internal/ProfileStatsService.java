package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.GroupedTally;
import com.typer.predictions.internal.domain.PredictionTally;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.CompetitionPort.CompetitionRef;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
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
    private final FixturePort fixturePort;
    private final CompetitionPort competitionPort;
    private final CurrentUserPort currentUserPort;

    @Transactional(readOnly = true)
    public ProfileStats stats() {
        PredictionTally tally = repository.tallyByUser(currentUserPort.currentUserId());
        return new ProfileStats(tally.placed(), accuracy(tally.won(), tally.settled()), tally.points());
    }

    @Transactional(readOnly = true)
    public List<CompetitionAccuracy> competitionAccuracy() {
        UUID userId = currentUserPort.currentUserId();
        Map<Long, Hits> byCompetition = new HashMap<>();
        collectMatchBets(userId, byCompetition);
        collectSeasonBets(userId, byCompetition);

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

    private void collectMatchBets(UUID userId, Map<Long, Hits> byCompetition) {
        List<GroupedTally> byFixture = repository.tallyByFixture(userId);
        if (byFixture.isEmpty()) {
            return;
        }
        Map<Long, Long> leagues = fixturePort.leaguesOf(byFixture.stream().map(GroupedTally::key).toList());
        byFixture.forEach(tally -> {
            Long leagueApiId = leagues.get(tally.key());
            if (leagueApiId != null) {
                byCompetition.merge(leagueApiId, Hits.of(tally), Hits::plus);
            }
        });
    }

    private void collectSeasonBets(UUID userId, Map<Long, Hits> byCompetition) {
        repository.tallyByLeague(userId)
                .forEach(tally -> byCompetition.merge(tally.key(), Hits.of(tally), Hits::plus));
    }

    private static CompetitionAccuracy row(CompetitionRef competition, Hits hits) {
        return new CompetitionAccuracy(competition.apiId(), competition.name(), competition.logo(),
                (double) hits.won() / hits.settled(), hits.settled());
    }

    private static Double accuracy(long won, long settled) {
        return settled == 0 ? null : (double) won / settled;
    }

    private record Hits(long settled, long won) {

        static Hits of(GroupedTally tally) {
            return new Hits(tally.settled(), tally.won());
        }

        Hits plus(Hits other) {
            return new Hits(settled + other.settled, won + other.won);
        }
    }
}
