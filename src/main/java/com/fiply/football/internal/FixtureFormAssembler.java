package com.fiply.football.internal;

import com.fiply.football.FixtureForm;
import com.fiply.football.FixtureStatus;
import com.fiply.football.TeamInfo;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixturePrediction;
import com.fiply.football.internal.domain.FixturePredictionRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.HeadToHeadMatch;
import com.fiply.football.internal.domain.HeadToHeadRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamFormMatch;
import com.fiply.football.internal.domain.TeamFormMatchRepository;
import com.fiply.football.internal.domain.TeamPair;
import com.fiply.football.internal.domain.TeamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    private final HeadToHeadRepository headToHeadRepository;
    private final TeamFormMatchRepository teamFormMatchRepository;
    private final TeamRepository teamRepository;
    private final MediaUrls mediaUrls;

    FixtureForm assemble(Fixture fixture, Long competitionApiId) {
        Team home = fixture.getHomeTeam();
        Team away = fixture.getAwayTeam();
        OffsetDateTime before = fixture.getKickoffAt();
        List<FixtureForm.RecentMatch> homeRecent = recentMatches(home, null, before);
        List<FixtureForm.RecentMatch> awayRecent = recentMatches(away, null, before);
        return new FixtureForm(
                fixture.getApiId(),
                teamForm(home, competitionApiId == null ? homeRecent : recentMatches(home, competitionApiId, before)),
                teamForm(away, competitionApiId == null ? awayRecent : recentMatches(away, competitionApiId, before)),
                headToHead(home, away, before),
                potential(fixture.getApiId()),
                availableCompetitions(homeRecent, awayRecent));
    }

    private static List<FixtureForm.CompetitionRef> availableCompetitions(List<FixtureForm.RecentMatch> homeRecent,
                                                                          List<FixtureForm.RecentMatch> awayRecent) {
        return Stream.concat(homeRecent.stream(), awayRecent.stream())
                .collect(Collectors.toMap(
                        FixtureForm.RecentMatch::competitionApiId,
                        match -> new FixtureForm.CompetitionRef(match.competitionApiId(), match.competitionName()),
                        (first, second) -> first,
                        LinkedHashMap::new))
                .values().stream()
                .toList();
    }

    private List<FixtureForm.RecentMatch> recentMatches(Team team, Long competitionApiId, OffsetDateTime before) {
        List<Fixture> own = competitionApiId == null
                ? fixtureRepository.findRecentByTeam(team, FixtureStatus.FINISHED, before, RECENT_MATCHES)
                : fixtureRepository.findRecentByTeamAndLeague(
                        team, competitionApiId, FixtureStatus.FINISHED, before, RECENT_MATCHES);
        List<TeamFormMatch> fromProvider = competitionApiId == null
                ? teamFormMatchRepository.findRecent(team.getApiId(), before, RECENT_MATCHES)
                : teamFormMatchRepository.findRecentInLeague(team.getApiId(), competitionApiId, before, RECENT_MATCHES);

        Map<Long, FixtureForm.RecentMatch> byFixture = new LinkedHashMap<>();
        own.forEach(match -> byFixture.put(match.getApiId(), toRecentMatch(match, team)));
        if (!fromProvider.isEmpty()) {
            Map<Long, Team> knownOpponents = knownOpponents(fromProvider, team);
            fromProvider.forEach(match -> byFixture.putIfAbsent(match.getFixtureApiId(),
                    toRecentMatch(match, team, knownOpponents)));
        }
        return byFixture.values().stream()
                .sorted(Comparator.comparing(FixtureForm.RecentMatch::kickoffAt).reversed())
                .limit(RECENT_MATCHES.max())
                .toList();
    }

    private Map<Long, Team> knownOpponents(List<TeamFormMatch> matches, Team team) {
        Set<Long> opponentApiIds = matches.stream()
                .map(match -> opponentOf(match, team).apiId())
                .collect(Collectors.toSet());
        return teamRepository.findByApiIdIn(opponentApiIds).stream()
                .collect(Collectors.toMap(Team::getApiId, Function.identity()));
    }

    private FixtureForm.TeamForm teamForm(Team team, List<FixtureForm.RecentMatch> matches) {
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
        Map<Long, FixtureForm.RecentMatch> byFixture = new LinkedHashMap<>();
        fixtureRepository.findHeadToHead(home, away, FixtureStatus.FINISHED, before, HEAD_TO_HEAD_MATCHES)
                .forEach(match -> byFixture.put(match.getApiId(), toRecentMatch(match, home)));
        providerMeetings(home, away, before)
                .forEach(match -> byFixture.putIfAbsent(match.fixtureApiId(), match));
        List<FixtureForm.RecentMatch> fromHomeSide = byFixture.values().stream()
                .sorted(Comparator.comparing(FixtureForm.RecentMatch::kickoffAt).reversed())
                .limit(HEAD_TO_HEAD_MATCHES.max())
                .toList();
        int homeWins = (int) fromHomeSide.stream().filter(match -> WIN.equals(match.outcome())).count();
        int draws = (int) fromHomeSide.stream().filter(match -> DRAW.equals(match.outcome())).count();
        int awayWins = (int) fromHomeSide.stream().filter(match -> LOSS.equals(match.outcome())).count();
        return new FixtureForm.HeadToHead(homeWins, draws, awayWins, fromHomeSide);
    }

    private List<FixtureForm.RecentMatch> providerMeetings(Team home, Team away, OffsetDateTime before) {
        if (Objects.equals(home.getApiId(), away.getApiId())) {
            return List.of();
        }
        TeamPair teams = TeamPair.of(home.getApiId(), away.getApiId());
        return headToHeadRepository.findMeetings(teams.lowApiId(), teams.highApiId(), before, HEAD_TO_HEAD_MATCHES)
                .stream()
                .map(match -> toRecentMatch(match, home, away))
                .toList();
    }

    private FixtureForm.MatchPotential potential(long fixtureApiId) {
        return predictionRepository.findByFixtureApiId(fixtureApiId)
                .filter(FixturePrediction::hasForecast)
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

    private FixtureForm.RecentMatch toRecentMatch(Fixture match, Team team) {
        boolean playedAtHome = match.getHomeTeam().getApiId().equals(team.getApiId());
        League league = match.getSeason().getLeague();
        return recentMatch(match.getApiId(), match.getKickoffAt(), league.getApiId(), league.getName(),
                league.getLogo(), toTeamInfo(playedAtHome ? match.getAwayTeam() : match.getHomeTeam()),
                playedAtHome, match.getGoalsHome(), match.getGoalsAway());
    }

    private FixtureForm.RecentMatch toRecentMatch(HeadToHeadMatch match, Team team, Team opponent) {
        return recentMatch(match.getFixtureApiId(), match.getKickoffAt(), match.getLeagueApiId(),
                match.getLeagueName(), match.getLeagueLogo(), toTeamInfo(opponent),
                match.getHomeTeamApiId().equals(team.getApiId()), match.getGoalsHome(), match.getGoalsAway());
    }

    private FixtureForm.RecentMatch toRecentMatch(TeamFormMatch match, Team team,
                                                  Map<Long, Team> knownOpponents) {
        TeamFormMatch.ProviderTeam opponent = opponentOf(match, team);
        Team known = knownOpponents.get(opponent.apiId());
        TeamInfo opponentInfo = known != null
                ? toTeamInfo(known)
                : new TeamInfo(opponent.apiId(), opponent.name(), null, mediaUrls.resolve(opponent.logo()),
                        team.getNational());
        return recentMatch(match.getFixtureApiId(), match.getKickoffAt(), match.getLeagueApiId(),
                match.getLeagueName(), match.getLeagueLogo(), opponentInfo,
                match.getHomeTeamApiId().equals(team.getApiId()), match.getGoalsHome(), match.getGoalsAway());
    }

    private static TeamFormMatch.ProviderTeam opponentOf(TeamFormMatch match, Team team) {
        return match.getHomeTeamApiId().equals(team.getApiId()) ? match.away() : match.home();
    }

    private FixtureForm.RecentMatch recentMatch(long fixtureApiId, OffsetDateTime kickoffAt, Long leagueApiId,
                                                String leagueName, String leagueLogo, TeamInfo opponent,
                                                boolean playedAtHome, Integer goalsHome, Integer goalsAway) {
        Integer goalsFor = playedAtHome ? goalsHome : goalsAway;
        Integer goalsAgainst = playedAtHome ? goalsAway : goalsHome;
        return new FixtureForm.RecentMatch(fixtureApiId, kickoffAt, leagueApiId, leagueName, mediaUrls.resolve(leagueLogo),
                opponent, playedAtHome, goalsFor, goalsAgainst, outcome(goalsFor, goalsAgainst));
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

    private TeamInfo toTeamInfo(Team team) {
        return new TeamInfo(team.getApiId(), team.getName(), team.getCode(), mediaUrls.resolve(team.getLogo()),
                team.getNational());
    }
}
