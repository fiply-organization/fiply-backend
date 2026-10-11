package com.fiply.football.internal;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Season;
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
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
class FootballCompetitionCalendar implements CompetitionCalendar {

    private static final Set<FixtureStatus> PLAYED_OR_CALLED_OFF = EnumSet.of(FixtureStatus.FINISHED,
            FixtureStatus.CANCELLED);

    private final SeasonRepository seasonRepository;
    private final FixtureRepository fixtureRepository;
    private final Clock clock;
    private final ZoneId displayZone;
    private final Set<Long> leaguePhaseApiIds;

    FootballCompetitionCalendar(SeasonRepository seasonRepository, FixtureRepository fixtureRepository, Clock clock,
                                @Value("${app.display-zone:Europe/Warsaw}") String displayZone,
                                @Value("${app.football.knockout-league-ids:}") Set<Long> leaguePhaseApiIds) {
        this.seasonRepository = seasonRepository;
        this.fixtureRepository = fixtureRepository;
        this.clock = clock;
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
        OffsetDateTime now = OffsetDateTime.now(clock);
        LocalDate today = now.atZoneSameInstant(displayZone).toLocalDate();
        Map<CompetitionSeason, SeasonFacts> facts = new LinkedHashMap<>();
        for (CompetitionSeason wanted : seasons) {
            if (facts.containsKey(wanted)) {
                continue;
            }
            seasonRepository.findByLeague_ApiIdAndYear(wanted.leagueApiId(), wanted.seasonYear())
                    .ifPresent(season -> facts.put(wanted,
                            new SeasonFacts(phase(season, now, today), SeasonLabels.of(season))));
        }
        return Map.copyOf(facts);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeasonSpan> spansOverlapping(Collection<Long> leagueApiIds, LocalDate from, LocalDate to) {
        if (leagueApiIds.isEmpty()) {
            return List.of();
        }
        List<SeasonSpan> spans = new ArrayList<>();
        for (Season season : seasonRepository.findByLeague_ApiIdIn(leagueApiIds)) {
            if (season.getYear() == null) {
                continue;
            }
            LocalDate startsOn = season.getStartDate() != null ? season.getStartDate()
                    : fixtureRepository.findEarliestKickoff(season).map(this::day).orElse(null);
            LocalDate lastDay = latest(season.getEndDate(),
                    fixtureRepository.findLatestKickoff(season).map(this::day).orElse(null));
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

    private Phase phase(Season season, OffsetDateTime now, LocalDate today) {
        boolean started = fixtureRepository.findEarliestKickoff(season)
                .map(firstKickoff -> !firstKickoff.isAfter(now))
                .orElse(false);
        if (!started) {
            return Phase.UPCOMING;
        }
        boolean stillPlayed = fixtureRepository.existsBySeasonAndStatusNotIn(season, PLAYED_OR_CALLED_OFF)
                || (season.getEndDate() != null && !season.getEndDate().isBefore(today))
                || awaitsItsFinal(season);
        return stillPlayed ? Phase.IN_PLAY : Phase.FINISHED;
    }

    private boolean awaitsItsFinal(Season season) {
        return CompetitionFormat.isDecidedByFinal(season.getLeague(), leaguePhaseApiIds)
                && CompetitionFormat.playedFinal(fixtureRepository, season).isEmpty();
    }
}
