package com.typer.football.internal.sync;

import com.typer.football.KnockoutRound;
import com.typer.football.internal.client.dto.fixture.FixtureDto;

import java.time.OffsetDateTime;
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

    private static final Set<String> PLAYED = Set.of("FT", "AET", "PEN", "AWD", "WO");
    private static final Set<String> LINEUPS_PLAYED = Set.of("FT", "AET", "PEN");

    private SeasonTeamResults() {
    }

    static List<Result> of(List<FixtureDto> fixtures) {
        Map<Long, Reached> reached = new HashMap<>();
        Map<Long, Integer> places = new HashMap<>();
        fixtures.stream()
                .filter(SeasonTeamResults::played)
                .sorted(Comparator.comparing(dto -> dto.fixture().date()))
                .forEach(dto -> {
                    String round = dto.league() == null ? null : dto.league().round();
                    Stage stage = stageOf(round);
                    note(reached, dto.teams().home().id(), stage, dto.fixture().date());
                    note(reached, dto.teams().away().id(), stage, dto.fixture().date());
                    placesFrom(dto, stage, places);
                });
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

    private static void placesFrom(FixtureDto dto, Stage stage, Map<Long, Integer> places) {
        boolean finalMatch = KnockoutRound.FINAL.name().equals(stage.code()) && stage.decides();
        boolean thirdPlace = stage.thirdPlace();
        if (!finalMatch && !thirdPlace) {
            return;
        }
        Boolean homeWon = dto.teams().home().winner();
        Boolean awayWon = dto.teams().away().winner();
        if (!Boolean.TRUE.equals(homeWon) && !Boolean.TRUE.equals(awayWon)) {
            return;
        }
        int best = finalMatch ? 1 : 3;
        places.put(dto.teams().home().id(), Boolean.TRUE.equals(homeWon) ? best : best + 1);
        places.put(dto.teams().away().id(), Boolean.TRUE.equals(awayWon) ? best : best + 1);
    }

    static Stage stageOf(String round) {
        return KnockoutRound.of(round)
                .map(knockout -> switch (knockout) {
                    case THIRD_PLACE -> new Stage(KnockoutRound.SEMI_FINALS.name(), null, true, false);
                    case OTHER -> new Stage(KnockoutRound.OTHER.name(), round, false, false);
                    default -> new Stage(knockout.name(), null, false, knockout == KnockoutRound.FINAL);
                })
                .orElseGet(() -> new Stage(tableStage(round), null, false, false));
    }

    private static String tableStage(String round) {
        String normalized = round == null ? "" : round.toLowerCase(Locale.ROOT);
        if (normalized.contains("league stage") || normalized.contains("league phase")) {
            return LEAGUE_PHASE;
        }
        if (normalized.contains("group")) {
            return GROUP_STAGE;
        }
        return REGULAR_SEASON;
    }

    record Stage(String code, String label, boolean thirdPlace, boolean decides) {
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
