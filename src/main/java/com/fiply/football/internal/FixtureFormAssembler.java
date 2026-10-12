package com.fiply.football.internal;

import com.fiply.football.FixtureForm;
import com.fiply.football.FixtureStatus;
import com.fiply.football.TeamInfo;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixturePrediction;
import com.fiply.football.internal.domain.FixturePredictionRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Team;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
class FixtureFormAssembler {

    private static final Limit RECENT_MATCHES = Limit.of(5);
    private static final Limit HEAD_TO_HEAD_MATCHES = Limit.of(5);
    private static final String WIN = "W";
    private static final String DRAW = "D";
    private static final String LOSS = "L";
    private static final String UNKNOWN = "-";

    private final FixtureRepository fixtureRepository;
    private final FixturePredictionRepository predictionRepository;

    FixtureForm assemble(Fixture fixture, Long competitionApiId) {
        return new FixtureForm(
                fixture.getApiId(),
                teamForm(fixture.getHomeTeam(), competitionApiId, fixture.getKickoffAt()),
                teamForm(fixture.getAwayTeam(), competitionApiId, fixture.getKickoffAt()),
                headToHead(fixture.getHomeTeam(), fixture.getAwayTeam(), fixture.getKickoffAt()),
                potential(fixture.getApiId()),
                availableCompetitions(fixture));
    }

    private List<FixtureForm.CompetitionRef> availableCompetitions(Fixture fixture) {
        return Stream.of(fixture.getHomeTeam(), fixture.getAwayTeam())
                .flatMap(team -> fixtureRepository.findRecentByTeam(
                        team, FixtureStatus.FINISHED, fixture.getKickoffAt(), RECENT_MATCHES).stream())
                .map(match -> match.getSeason().getLeague())
                .collect(Collectors.toMap(
                        League::getApiId,
                        league -> new FixtureForm.CompetitionRef(league.getApiId(), league.getName()),
                        (first, second) -> first,
                        LinkedHashMap::new))
                .values().stream()
                .toList();
    }

    private FixtureForm.TeamForm teamForm(Team team, Long competitionApiId, OffsetDateTime before) {
        List<Fixture> recent = competitionApiId == null
                ? fixtureRepository.findRecentByTeam(team, FixtureStatus.FINISHED, before, RECENT_MATCHES)
                : fixtureRepository.findRecentByTeamAndLeague(
                        team, competitionApiId, FixtureStatus.FINISHED, before, RECENT_MATCHES);

        List<FixtureForm.RecentMatch> matches = recent.stream()
                .map(match -> toRecentMatch(match, team))
                .toList();

        int goalsFor = sumKnown(matches, FixtureForm.RecentMatch::goalsFor);
        int goalsAgainst = sumKnown(matches, FixtureForm.RecentMatch::goalsAgainst);

        return new FixtureForm.TeamForm(
                toTeamInfo(team),
                formString(matches),
                goalsFor,
                goalsAgainst,
                streak(matches, match -> WIN.equals(match.outcome())),
                streak(matches, match -> match.goalsAgainst() != null && match.goalsAgainst() == 0),
                matches);
    }

    private FixtureForm.HeadToHead headToHead(Team home, Team away, OffsetDateTime before) {
        List<Fixture> matches = fixtureRepository.findHeadToHead(
                home, away, FixtureStatus.FINISHED, before, HEAD_TO_HEAD_MATCHES);
        List<FixtureForm.RecentMatch> fromHomeSide = matches.stream()
                .map(match -> toRecentMatch(match, home))
                .toList();
        int homeWins = (int) fromHomeSide.stream().filter(match -> WIN.equals(match.outcome())).count();
        int draws = (int) fromHomeSide.stream().filter(match -> DRAW.equals(match.outcome())).count();
        int awayWins = (int) fromHomeSide.stream().filter(match -> LOSS.equals(match.outcome())).count();
        return new FixtureForm.HeadToHead(homeWins, draws, awayWins, fromHomeSide);
    }

    private FixtureForm.MatchPotential potential(long fixtureApiId) {
        return predictionRepository.findByFixtureApiId(fixtureApiId)
                .map(FixtureFormAssembler::toPotential)
                .orElse(null);
    }

    private static FixtureForm.MatchPotential toPotential(FixturePrediction prediction) {
        List<FixtureForm.Comparison> comparisons = List.of(
                new FixtureForm.Comparison("FORM", prediction.getFormHome(), prediction.getFormAway()),
                new FixtureForm.Comparison("ATTACK", prediction.getAttackHome(), prediction.getAttackAway()),
                new FixtureForm.Comparison("DEFENCE", prediction.getDefenceHome(), prediction.getDefenceAway()),
                new FixtureForm.Comparison("RESULT_FORECAST", prediction.getPoissonHome(), prediction.getPoissonAway()),
                new FixtureForm.Comparison("HEAD_TO_HEAD", prediction.getH2hHome(), prediction.getH2hAway()),
                new FixtureForm.Comparison("GOALS", prediction.getGoalsHome(), prediction.getGoalsAway()),
                new FixtureForm.Comparison("FAVOURITE", prediction.getTotalHome(), prediction.getTotalAway()));
        return new FixtureForm.MatchPotential(
                prediction.getPercentHome(),
                prediction.getPercentDraw(),
                prediction.getPercentAway(),
                prediction.getWinnerTeamApiId(),
                prediction.getAdvice(),
                comparisons);
    }

    private static FixtureForm.RecentMatch toRecentMatch(Fixture match, Team team) {
        boolean playedAtHome = match.getHomeTeam().getApiId().equals(team.getApiId());
        Integer goalsFor = playedAtHome ? match.getGoalsHome() : match.getGoalsAway();
        Integer goalsAgainst = playedAtHome ? match.getGoalsAway() : match.getGoalsHome();
        Team opponent = playedAtHome ? match.getAwayTeam() : match.getHomeTeam();
        return new FixtureForm.RecentMatch(
                match.getApiId(),
                match.getKickoffAt(),
                match.getSeason().getLeague().getApiId(),
                match.getSeason().getLeague().getName(),
                toTeamInfo(opponent),
                playedAtHome,
                goalsFor,
                goalsAgainst,
                outcome(goalsFor, goalsAgainst));
    }

    private static String outcome(Integer goalsFor, Integer goalsAgainst) {
        if (goalsFor == null || goalsAgainst == null) {
            return null;
        }
        if (goalsFor > goalsAgainst) {
            return WIN;
        }
        return goalsFor.equals(goalsAgainst) ? DRAW : LOSS;
    }

    private static String formString(List<FixtureForm.RecentMatch> matches) {
        List<FixtureForm.RecentMatch> oldestFirst = new ArrayList<>(matches);
        Collections.reverse(oldestFirst);
        StringBuilder form = new StringBuilder();
        oldestFirst.stream()
                .map(FixtureForm.RecentMatch::outcome)
                .map(outcome -> outcome == null ? UNKNOWN : outcome)
                .forEach(form::append);
        return form.toString();
    }

    private static int streak(List<FixtureForm.RecentMatch> newestFirst,
                              Predicate<FixtureForm.RecentMatch> holds) {
        int count = 0;
        for (FixtureForm.RecentMatch match : newestFirst) {
            if (!holds.test(match)) {
                return count;
            }
            count++;
        }
        return count;
    }

    private static int sumKnown(List<FixtureForm.RecentMatch> matches,
                                Function<FixtureForm.RecentMatch, Integer> goals) {
        return matches.stream()
                .map(goals)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
    }

    private static TeamInfo toTeamInfo(Team team) {
        return new TeamInfo(team.getApiId(), team.getName(), team.getCode(), team.getLogo(), team.getNational());
    }
}
