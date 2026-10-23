package com.fiply.football.internal.sync;

import com.fiply.football.KnockoutRound;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class SeasonTeamResults {

    static final String REGULAR_SEASON = "REGULAR_SEASON";
    static final String GROUP_STAGE = "GROUP_STAGE";
    static final String LEAGUE_PHASE = "LEAGUE_PHASE";
    static final String QUALIFYING = "QUALIFYING";

    private static final Set<String> PLAYED = Set.of("FT", "AET", "PEN", "AWD", "WO");
    private static final Set<String> LINEUPS_PLAYED = Set.of("FT", "AET", "PEN");

    private SeasonTeamResults() {
    }

    static List<Result> of(List<FixtureDto> fixtures) {
        List<FixtureDto> played = fixtures.stream()
                .filter(SeasonTeamResults::played)
                .sorted(Comparator.comparing(dto -> dto.fixture().date()))
                .toList();
        boolean afterLeaguePhase = played.stream().anyMatch(dto -> KnockoutRound.namesLeaguePhase(roundOf(dto)));
        OffsetDateTime tableStageStarts = played.stream()
                .filter(dto -> !stageOf(roundOf(dto), afterLeaguePhase).knockout())
                .map(dto -> dto.fixture().date())
                .findFirst()
                .orElse(null);
        Map<Long, Reached> reached = new HashMap<>();
        Map<Boolean, List<FixtureDto>> deciders = new HashMap<>();
        for (FixtureDto dto : played) {
            Stage stage = stageOf(roundOf(dto), afterLeaguePhase);
            if (stage.knockout() && tableStageStarts != null && dto.fixture().date().isBefore(tableStageStarts)) {
                stage = new Stage(QUALIFYING, roundOf(dto), false, false);
            }
            note(reached, dto.teams().home().id(), stage, dto.fixture().date());
            note(reached, dto.teams().away().id(), stage, dto.fixture().date());
            if (stage.decides() || stage.thirdPlace()) {
                deciders.computeIfAbsent(stage.decides(), finalMatch -> new ArrayList<>()).add(dto);
            }
        }
        Map<Long, Integer> places = new HashMap<>();
        placesFrom(deciders.getOrDefault(true, List.of()), 1, places);
        placesFrom(deciders.getOrDefault(false, List.of()), 3, places);
        return reached.entrySet().stream()
                .map(entry -> new Result(entry.getKey(), entry.getValue().stage().code(),
                        entry.getValue().stage().label(), places.get(entry.getKey())))
                .sorted(Comparator.comparing(Result::teamApiId))
                .toList();
    }

    private static boolean played(FixtureDto dto) {
        return dto.fixture() != null && dto.fixture().date() != null && dto.fixture().status() != null
                && PLAYED.contains(dto.fixture().status().shortStatus())
                && dto.teams() != null && dto.teams().home() != null && dto.teams().away() != null
                && dto.teams().home().id() != null && dto.teams().away().id() != null;
    }

    private static void note(Map<Long, Reached> reached, long teamApiId, Stage stage, OffsetDateTime at) {
        reached.merge(teamApiId, new Reached(stage, at),
                (before, now) -> now.at().isBefore(before.at()) ? before : now);
    }

    private static String roundOf(FixtureDto dto) {
        return dto.league() == null ? null : dto.league().round();
    }

    private static void placesFrom(List<FixtureDto> legs, int best, Map<Long, Integer> places) {
        if (legs.isEmpty()) {
            return;
        }
        FixtureDto last = legs.getLast();
        long home = last.teams().home().id();
        long away = last.teams().away().id();
        Map<Long, Integer> aggregate = new HashMap<>();
        boolean goalsKnown = true;
        for (FixtureDto leg : legs) {
            if (leg.goals() == null || leg.goals().home() == null || leg.goals().away() == null) {
                goalsKnown = false;
                break;
            }
            aggregate.merge(leg.teams().home().id(), leg.goals().home(), Integer::sum);
            aggregate.merge(leg.teams().away().id(), leg.goals().away(), Integer::sum);
        }
        Long winner = null;
        if (goalsKnown && legs.size() > 1) {
            int homeGoals = aggregate.getOrDefault(home, 0);
            int awayGoals = aggregate.getOrDefault(away, 0);
            if (homeGoals != awayGoals) {
                winner = homeGoals > awayGoals ? home : away;
            }
        }
        if (winner == null) {
            if (Boolean.TRUE.equals(last.teams().home().winner())) {
                winner = home;
            } else if (Boolean.TRUE.equals(last.teams().away().winner())) {
                winner = away;
            } else {
                return;
            }
        }
        places.put(winner, best);
        places.put(winner == home ? away : home, best + 1);
    }

    static Stage stageOf(String round, boolean afterLeaguePhase) {
        return KnockoutRound.of(round, afterLeaguePhase)
                .map(knockout -> switch (knockout) {
                    case THIRD_PLACE -> new Stage(KnockoutRound.SEMI_FINALS.name(), null, true, false);
                    case OTHER -> new Stage(KnockoutRound.OTHER.name(), round, false, false);
                    default -> new Stage(knockout.name(), null, false, knockout == KnockoutRound.FINAL);
                })
                .orElseGet(() -> new Stage(tableStage(round), null, false, false));
    }

    private static String tableStage(String round) {
        String normalized = round == null ? "" : round.toLowerCase(Locale.ROOT);
        if (KnockoutRound.namesLeaguePhase(round)) {
            return LEAGUE_PHASE;
        }
        if (normalized.contains("group")) {
            return GROUP_STAGE;
        }
        return REGULAR_SEASON;
    }

    record Stage(String code, String label, boolean thirdPlace, boolean decides) {

        boolean knockout() {
            return !REGULAR_SEASON.equals(code) && !GROUP_STAGE.equals(code) && !LEAGUE_PHASE.equals(code);
        }
    }

    private record Reached(Stage stage, OffsetDateTime at) {
    }

    record Result(long teamApiId, String stage, String stageLabel, Integer finalPlace) {
    }

    record PlayedMatch(long fixtureApiId, long homeTeamApiId, long awayTeamApiId, int homeGoals, int awayGoals) {
    }

    static List<PlayedMatch> withLineups(List<FixtureDto> fixtures) {
        return fixtures.stream()
                .filter(SeasonTeamResults::played)
                .filter(dto -> LINEUPS_PLAYED.contains(dto.fixture().status().shortStatus()))
                .filter(dto -> dto.fixture().id() != null && dto.goals() != null
                        && dto.goals().home() != null && dto.goals().away() != null)
                .map(dto -> new PlayedMatch(dto.fixture().id(), dto.teams().home().id(), dto.teams().away().id(),
                        dto.goals().home(), dto.goals().away()))
                .toList();
    }
}
