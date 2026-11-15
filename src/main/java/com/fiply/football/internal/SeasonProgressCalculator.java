package com.fiply.football.internal;

import com.fiply.football.KnockoutRound;
import com.fiply.football.SeasonProgress;
import com.fiply.football.internal.domain.RoundTally;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class SeasonProgressCalculator {

    private static final Pattern NUMBERED_ROUND = Pattern.compile("-\\s*(\\d+)\\s*$");

    private SeasonProgressCalculator() {
    }

    static SeasonProgress of(Collection<RoundTally> rounds, LocalDate startsOn, LocalDate endsOn) {
        long fixtures = rounds.stream().mapToLong(RoundTally::fixtures).sum();
        long done = rounds.stream().mapToLong(RoundTally::done).sum();
        List<RoundTally> numbered = rounds.stream()
                .filter(round -> KnockoutRound.of(round.round()).isEmpty() && number(round.round()).isPresent())
                .toList();
        Integer roundsTotal = numbered.stream()
                .map(round -> number(round.round()).getAsInt())
                .max(Integer::compare)
                .orElse(null);
        Integer roundsPlayed = numbered.isEmpty() ? null : (int) numbered.stream()
                .collect(Collectors.groupingBy(round -> number(round.round()).getAsInt(),
                        Collectors.reducing(true, round -> round.done().equals(round.fixtures()), Boolean::logicalAnd)))
                .values().stream()
                .filter(Boolean::booleanValue)
                .count();
        boolean afterLeaguePhase = rounds.stream().anyMatch(round -> KnockoutRound.namesLeaguePhase(round.round()));
        Optional<RoundTally> stage = currentKnockout(rounds, numbered);
        return new SeasonProgress(
                fixtures == 0 ? 0.0 : (double) done / fixtures,
                roundsPlayed,
                roundsTotal,
                stage.flatMap(round -> KnockoutRound.of(round.round(), afterLeaguePhase)).orElse(null),
                stage.map(RoundTally::round).orElse(null),
                startsOn,
                endsOn);
    }

    private static Optional<RoundTally> currentKnockout(Collection<RoundTally> rounds, List<RoundTally> numbered) {
        List<RoundTally> knockout = rounds.stream()
                .filter(round -> KnockoutRound.of(round.round()).isPresent())
                .toList();
        Optional<RoundTally> underWay = knockout.stream()
                .filter(round -> round.firstPendingKickoff() != null)
                .min(Comparator.comparing(RoundTally::firstPendingKickoff));
        if (underWay.isPresent()) {
            boolean numberedStillAhead = numbered.stream()
                    .anyMatch(round -> round.firstPendingKickoff() != null
                            && round.firstPendingKickoff().isBefore(underWay.get().firstPendingKickoff()));
            return numberedStillAhead ? Optional.empty() : underWay;
        }
        boolean numberedPending = numbered.stream().anyMatch(round -> round.firstPendingKickoff() != null);
        if (numberedPending || knockout.isEmpty()) {
            return Optional.empty();
        }
        return knockout.stream()
                .filter(round -> round.lastKickoff() != null)
                .max(Comparator.comparing(RoundTally::lastKickoff));
    }

    private static OptionalInt number(String round) {
        if (round == null) {
            return OptionalInt.empty();
        }
        Matcher matcher = NUMBERED_ROUND.matcher(round);
        return matcher.find() ? OptionalInt.of(Integer.parseInt(matcher.group(1))) : OptionalInt.empty();
    }
}
