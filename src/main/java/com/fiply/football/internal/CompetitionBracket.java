package com.fiply.football.internal;

import com.fiply.football.BracketLeg;
import com.fiply.football.BracketRound;
import com.fiply.football.BracketTie;
import com.fiply.football.BracketView;
import com.fiply.football.FixtureStatus;
import com.fiply.football.KnockoutRound;
import com.fiply.football.TeamInfo;
import com.fiply.football.internal.domain.BracketPathRepository;
import com.fiply.football.internal.domain.BracketPathTie;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
class CompetitionBracket {

    private final FixtureRepository fixtureRepository;
    private final BracketPathRepository bracketPathRepository;
    private final MediaUrls mediaUrls;
    private final SeasonLabels seasonLabels;
    private final Set<Long> knockoutLeagueApiIds;

    CompetitionBracket(FixtureRepository fixtureRepository, BracketPathRepository bracketPathRepository,
                       MediaUrls mediaUrls, SeasonLabels seasonLabels,
                       @Value("${app.football.knockout-league-ids:}") Set<Long> knockoutLeagueApiIds) {
        this.fixtureRepository = fixtureRepository;
        this.bracketPathRepository = bracketPathRepository;
        this.mediaUrls = mediaUrls;
        this.seasonLabels = seasonLabels;
        this.knockoutLeagueApiIds = Set.copyOf(knockoutLeagueApiIds);
    }

    BracketView of(long leagueApiId, Optional<Season> chosen) {
        if (chosen.isEmpty()) {
            return new BracketView(leagueApiId, null, null, List.of());
        }
        Season season = chosen.get();
        boolean cup = CompetitionFormat.isKnockout(season.getLeague(), knockoutLeagueApiIds);
        List<Fixture> fixtures = fixtureRepository.findSeasonFixturesWithTeams(season);
        OffsetDateTime tableStageStarts = CompetitionFormat.tableStageStart(fixtures);
        boolean afterLeaguePhase = fixtures.stream()
                .anyMatch(fixture -> KnockoutRound.namesLeaguePhase(fixture.getRound()));
        Map<String, List<Fixture>> byRound = new LinkedHashMap<>();
        for (Fixture fixture : fixtures) {
            if (belongsToBracket(fixture, cup) && !CompetitionFormat.isQualifying(fixture, tableStageStarts)) {
                byRound.computeIfAbsent(fixture.getRound(), round -> new ArrayList<>()).add(fixture);
            }
        }
        List<BracketRound> rounds = new ArrayList<>(byRound.size());
        List<BracketTie> previous = List.of();
        for (Map.Entry<String, List<Fixture>> round : byRound.entrySet()) {
            List<BracketTie> ties = new ArrayList<>();
            for (List<Fixture> legs : byPairing(round.getValue())) {
                ties.add(toTie(legs, previous));
            }
            KnockoutRound code = KnockoutRound.of(round.getKey(), afterLeaguePhase).orElse(KnockoutRound.OTHER);
            rounds.add(new BracketRound(code, round.getKey(), rounds.size(), List.copyOf(ties)));
            if (code != KnockoutRound.THIRD_PLACE) {
                previous = ties;
            }
        }
        return new BracketView(leagueApiId, season.getYear(), seasonLabels.of(season), alongPath(season, rounds));
    }

    private List<BracketRound> alongPath(Season season, List<BracketRound> rounds) {
        List<BracketPathTie> path = bracketPathRepository.findBySeasonOrderByPosition(season);
        if (path.isEmpty()) {
            return List.copyOf(rounds);
        }
        return BracketPathLayout.apply(rounds, path.getFirst().getRound(), path.stream()
                .map(tie -> Set.of(tie.getFirstTeamApiId(), tie.getSecondTeamApiId()))
                .toList());
    }

    private static boolean belongsToBracket(Fixture fixture, boolean cup) {
        return KnockoutRound.of(fixture.getRound())
                .filter(code -> cup || code != KnockoutRound.OTHER)
                .isPresent();
    }

    private static Collection<List<Fixture>> byPairing(List<Fixture> round) {
        Map<String, List<Fixture>> byPair = new LinkedHashMap<>();
        for (Fixture fixture : round) {
            long home = fixture.getHomeTeam().getApiId();
            long away = fixture.getAwayTeam().getApiId();
            String pair = Math.min(home, away) + ":" + Math.max(home, away);
            byPair.computeIfAbsent(pair, key -> new ArrayList<>()).add(fixture);
        }
        return byPair.values();
    }

    private BracketTie toTie(List<Fixture> legs, List<BracketTie> previous) {
        Fixture opener = legs.getFirst();
        Team home = opener.getHomeTeam();
        Team away = opener.getAwayTeam();
        Aggregate aggregate = aggregate(legs, away.getApiId());
        return new BracketTie(
                opener.getApiId(),
                toTeamInfo(home),
                toTeamInfo(away),
                aggregate.home(),
                aggregate.away(),
                aggregate.penaltyHome(),
                aggregate.penaltyAway(),
                tieWinner(legs, aggregate, home.getApiId(), away.getApiId()),
                legs.stream().map(CompetitionBracket::toLeg).toList(),
                feeders(previous, home.getApiId(), away.getApiId()));
    }

    private static Aggregate aggregate(List<Fixture> legs, long awayApiId) {
        Integer home = null;
        Integer away = null;
        Integer penaltyHome = null;
        Integer penaltyAway = null;
        for (Fixture leg : legs) {
            boolean flipped = leg.getHomeTeam().getApiId() == awayApiId;
            if (leg.getGoalsHome() == null || leg.getGoalsAway() == null) {
                continue;
            }
            home = (home == null ? 0 : home) + (flipped ? leg.getGoalsAway() : leg.getGoalsHome());
            away = (away == null ? 0 : away) + (flipped ? leg.getGoalsHome() : leg.getGoalsAway());
            if (leg.getPenaltyHome() != null && leg.getPenaltyAway() != null) {
                penaltyHome = flipped ? leg.getPenaltyAway() : leg.getPenaltyHome();
                penaltyAway = flipped ? leg.getPenaltyHome() : leg.getPenaltyAway();
            }
        }
        return new Aggregate(home, away, penaltyHome, penaltyAway);
    }

    private static Long tieWinner(List<Fixture> legs, Aggregate aggregate, long homeApiId, long awayApiId) {
        if (legs.size() == 1) {
            return legs.getFirst().winnerTeamApiId();
        }
        if (legs.stream().anyMatch(leg -> leg.getStatus() != FixtureStatus.FINISHED)
                || aggregate.home() == null || aggregate.away() == null) {
            return null;
        }
        if (aggregate.home() > aggregate.away()) {
            return homeApiId;
        }
        if (aggregate.home() < aggregate.away()) {
            return awayApiId;
        }
        if (aggregate.penaltyHome() == null || aggregate.penaltyAway() == null
                || aggregate.penaltyHome().equals(aggregate.penaltyAway())) {
            return null;
        }
        return aggregate.penaltyHome() > aggregate.penaltyAway() ? homeApiId : awayApiId;
    }

    private static List<Long> feeders(List<BracketTie> previous, long homeApiId, long awayApiId) {
        return previous.stream()
                .filter(tie -> played(tie, homeApiId) || played(tie, awayApiId))
                .map(BracketTie::id)
                .toList();
    }

    private static boolean played(BracketTie tie, long teamApiId) {
        return tie.home().apiId() == teamApiId || tie.away().apiId() == teamApiId;
    }

    private static BracketLeg toLeg(Fixture leg) {
        return new BracketLeg(
                leg.getApiId(),
                leg.getHomeTeam().getApiId(),
                leg.getAwayTeam().getApiId(),
                leg.getKickoffAt(),
                leg.getStatus(),
                leg.getGoalsHome(),
                leg.getGoalsAway(),
                leg.getPenaltyHome(),
                leg.getPenaltyAway(),
                leg.getStatus() == FixtureStatus.LIVE ? leg.getElapsed() : null,
                leg.getStatus() == FixtureStatus.LIVE ? leg.getElapsedExtra() : null);
    }

    private record Aggregate(Integer home, Integer away, Integer penaltyHome, Integer penaltyAway) {
    }

    private TeamInfo toTeamInfo(Team team) {
        return new TeamInfo(team.getApiId(), team.getName(), team.getCode(), mediaUrls.resolve(team.getLogo()),
                team.getNational());
    }
}
