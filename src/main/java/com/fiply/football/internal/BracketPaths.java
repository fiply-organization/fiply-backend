package com.fiply.football.internal;

import com.fiply.football.BracketRound;
import com.fiply.football.BracketTie;
import com.fiply.football.BracketView;
import com.fiply.football.FootballApi;
import com.fiply.football.KnockoutRound;
import com.fiply.football.internal.domain.BracketPathRepository;
import com.fiply.football.internal.domain.BracketPathTie;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BracketPaths {

    private final SeasonRepository seasonRepository;
    private final BracketPathRepository bracketPathRepository;
    private final FootballApi footballApi;

    public record Pair(long firstTeamApiId, long secondTeamApiId) {
    }

    public record Path(KnockoutRound round, List<Pair> ties) {
    }

    @Transactional(readOnly = true)
    public Optional<Path> find(long leagueApiId, int seasonYear) {
        List<BracketPathTie> stored = bracketPathRepository.findBySeasonOrderByPosition(season(leagueApiId, seasonYear));
        if (stored.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Path(stored.getFirst().getRound(), stored.stream()
                .map(tie -> new Pair(tie.getFirstTeamApiId(), tie.getSecondTeamApiId()))
                .toList()));
    }

    @Transactional
    @CacheEvict(cacheNames = FootballCacheConfig.COMPETITION_BRACKET, allEntries = true)
    public Path replace(long leagueApiId, int seasonYear, Path path) {
        Season season = season(leagueApiId, seasonYear);
        check(path, drawnPairs(footballApi.bracket(leagueApiId, seasonYear), path.round()));
        bracketPathRepository.deleteBySeason(season);
        List<BracketPathTie> rows = new ArrayList<>(path.ties().size());
        for (int position = 0; position < path.ties().size(); position++) {
            Pair pair = path.ties().get(position);
            rows.add(BracketPathTie.of(season, path.round(), position, pair.firstTeamApiId(), pair.secondTeamApiId()));
        }
        bracketPathRepository.saveAll(rows);
        return path;
    }

    @Transactional
    @CacheEvict(cacheNames = FootballCacheConfig.COMPETITION_BRACKET, allEntries = true)
    public void clear(long leagueApiId, int seasonYear) {
        bracketPathRepository.deleteBySeason(season(leagueApiId, seasonYear));
    }

    private Season season(long leagueApiId, int seasonYear) {
        return seasonRepository.findByLeague_ApiIdAndYear(leagueApiId, seasonYear)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Competition " + leagueApiId + " has no season " + seasonYear));
    }

    private static Set<Set<Long>> drawnPairs(BracketView bracket, KnockoutRound round) {
        Set<Set<Long>> pairs = new HashSet<>();
        bracket.rounds().stream()
                .filter(candidate -> candidate.code() == round)
                .map(BracketRound::ties)
                .flatMap(List::stream)
                .filter(tie -> tie.home() != null && tie.away() != null)
                .map(BracketPaths::teams)
                .forEach(pairs::add);
        return pairs;
    }

    private static Set<Long> teams(BracketTie tie) {
        return Set.of(tie.home().apiId(), tie.away().apiId());
    }

    private static void check(Path path, Set<Set<Long>> drawn) {
        if (!BracketPathLayout.startsAPath(path.round())) {
            throw new BracketPathRejectedException("A path starts at a round from ROUND_OF_128 to SEMI_FINALS, not "
                    + path.round());
        }
        int expected = BracketPathLayout.tieCount(path.round());
        if (path.ties().size() != expected) {
            throw new BracketPathRejectedException(path.round() + " has " + expected + " ties, the path lists "
                    + path.ties().size());
        }
        Set<Long> seen = new HashSet<>();
        for (Pair pair : path.ties()) {
            if (!seen.add(pair.firstTeamApiId()) || !seen.add(pair.secondTeamApiId())) {
                throw new BracketPathRejectedException("A team appears twice in the path");
            }
            if (!drawn.contains(Set.of(pair.firstTeamApiId(), pair.secondTeamApiId()))) {
                throw new BracketPathRejectedException("No " + path.round() + " tie between teams "
                        + pair.firstTeamApiId() + " and " + pair.secondTeamApiId() + " in this season's fixtures");
            }
        }
    }
}
