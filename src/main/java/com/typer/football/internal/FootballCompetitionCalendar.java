package com.typer.football.internal;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.shared.CompetitionCalendar;
import com.typer.shared.game.CompetitionSeason;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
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

    FootballCompetitionCalendar(SeasonRepository seasonRepository, FixtureRepository fixtureRepository, Clock clock,
                                @Value("${app.display-zone:Europe/Warsaw}") String displayZone) {
        this.seasonRepository = seasonRepository;
        this.fixtureRepository = fixtureRepository;
        this.clock = clock;
        this.displayZone = ZoneId.of(displayZone);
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

    private Phase phase(Season season, OffsetDateTime now, LocalDate today) {
        boolean started = fixtureRepository.findEarliestKickoff(season)
                .map(firstKickoff -> !firstKickoff.isAfter(now))
                .orElse(false);
        if (!started) {
            return Phase.UPCOMING;
        }
        boolean stillPlayed = fixtureRepository.existsBySeasonAndStatusNotIn(season, PLAYED_OR_CALLED_OFF)
                || (season.getEndDate() != null && !season.getEndDate().isBefore(today));
        return stillPlayed ? Phase.IN_PLAY : Phase.FINISHED;
    }
}
