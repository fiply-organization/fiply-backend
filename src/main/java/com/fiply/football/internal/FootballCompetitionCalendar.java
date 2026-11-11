package com.fiply.football.internal;

import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonKickoffSpan;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.shared.CompetitionCalendar;
import com.fiply.shared.game.CompetitionSeason;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
class FootballCompetitionCalendar implements CompetitionCalendar {

    private final SeasonRepository seasonRepository;
    private final FixtureRepository fixtureRepository;
    private final Clock clock;
    private final SeasonLabels seasonLabels;
    private final ZoneId displayZone;
    private final Set<Long> leaguePhaseApiIds;

    FootballCompetitionCalendar(SeasonRepository seasonRepository, FixtureRepository fixtureRepository, Clock clock,
                                SeasonLabels seasonLabels,
                                @Value("${app.display-zone:Europe/Warsaw}") String displayZone,
                                @Value("${app.football.knockout-league-ids:}") Set<Long> leaguePhaseApiIds) {
        this.seasonRepository = seasonRepository;
        this.fixtureRepository = fixtureRepository;
        this.clock = clock;
        this.seasonLabels = seasonLabels;
        this.displayZone = ZoneId.of(displayZone);
        this.leaguePhaseApiIds = Set.copyOf(leaguePhaseApiIds);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompetitionSeason> currentSeason(long leagueApiId) {
        return seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)
                .filter(season -> season.getYear() != null)
                .map(season -> new CompetitionSeason(leagueApiId, season.getYear()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<CompetitionSeason, SeasonFacts> facts(Collection<CompetitionSeason> seasons) {
        if (seasons.isEmpty()) {
            return Map.of();
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        LocalDate today = now.atZoneSameInstant(displayZone).toLocalDate();
        Set<CompetitionSeason> wanted = Set.copyOf(seasons);
        List<Season> found = seasonRepository.findWithLeagueByLeagueApiIds(
                        wanted.stream().map(CompetitionSeason::leagueApiId).collect(Collectors.toSet())).stream()
                .filter(season -> season.getYear() != null)
                .filter(season -> wanted.contains(new CompetitionSeason(season.getLeague().getApiId(), season.getYear())))
                .toList();
        Map<Long, SeasonKickoffSpan> spans = spansOf(found);
        Map<CompetitionSeason, SeasonFacts> facts = new LinkedHashMap<>();
        for (Season season : found) {
            facts.put(new CompetitionSeason(season.getLeague().getApiId(), season.getYear()),
                    new SeasonFacts(phase(season, spans.get(season.getId()), now, today), seasonLabels.of(season)));
        }
        return Map.copyOf(facts);
    }

    private Map<Long, SeasonKickoffSpan> spansOf(Collection<Season> seasons) {
        if (seasons.isEmpty()) {
            return Map.of();
        }
        return fixtureRepository.findKickoffSpans(seasons).stream()
                .collect(Collectors.toMap(SeasonKickoffSpan::seasonId, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeasonSpan> spansOverlapping(Collection<Long> leagueApiIds, LocalDate from, LocalDate to) {
        if (leagueApiIds.isEmpty()) {
            return List.of();
        }
        List<Season> seasons = seasonRepository.findWithLeagueByLeagueApiIds(leagueApiIds).stream()
                .filter(season -> season.getYear() != null)
                .toList();
        Map<Long, SeasonKickoffSpan> kickoffs = spansOf(seasons);
        List<SeasonSpan> spans = new ArrayList<>();
        for (Season season : seasons) {
            Optional<SeasonKickoffSpan> kickoff = Optional.ofNullable(kickoffs.get(season.getId()));
            LocalDate startsOn = season.getStartDate() != null ? season.getStartDate()
                    : kickoff.map(SeasonKickoffSpan::firstKickoff).map(this::day).orElse(null);
            LocalDate lastDay = latest(season.getEndDate(),
                    kickoff.map(SeasonKickoffSpan::lastKickoff).map(this::day).orElse(null));
            if (startsOn == null || lastDay == null || startsOn.isAfter(to) || lastDay.isBefore(from)) {
                continue;
            }
            spans.add(new SeasonSpan(season.getLeague().getApiId(), season.getYear(), startsOn, lastDay));
        }
        return List.copyOf(spans);
    }

    private LocalDate day(OffsetDateTime instant) {
        return instant.atZoneSameInstant(displayZone).toLocalDate();
    }

    private static LocalDate latest(LocalDate first, LocalDate second) {
        if (first == null) {
            return second;
        }
        if (second == null) {
            return first;
        }
        return first.isAfter(second) ? first : second;
    }

    private Phase phase(Season season, SeasonKickoffSpan kickoffs, OffsetDateTime now, LocalDate today) {
        boolean started = kickoffs != null && kickoffs.firstKickoff() != null
                && !kickoffs.firstKickoff().isAfter(now);
        if (!started) {
            return Phase.UPCOMING;
        }
        boolean stillPlayed = kickoffs.stillOpen() > 0
                || (season.getEndDate() != null && !season.getEndDate().isBefore(today))
                || awaitsItsFinal(season);
        return stillPlayed ? Phase.IN_PLAY : Phase.FINISHED;
    }

    private boolean awaitsItsFinal(Season season) {
        return CompetitionFormat.isDecidedByFinal(season.getLeague(), leaguePhaseApiIds)
                && CompetitionFormat.playedFinal(fixtureRepository, season).isEmpty();
    }
}
