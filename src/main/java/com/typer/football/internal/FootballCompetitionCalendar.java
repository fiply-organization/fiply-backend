package com.typer.football.internal;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.shared.CompetitionCalendar;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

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
    public Set<Long> inPlay(Collection<Long> leagueApiIds) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        LocalDate today = now.atZoneSameInstant(displayZone).toLocalDate();
        return leagueApiIds.stream()
                .distinct()
                .filter(leagueApiId -> seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)
                        .map(season -> inPlay(season, now, today))
                        .orElse(false))
                .collect(Collectors.toUnmodifiableSet());
    }

    private boolean inPlay(Season season, OffsetDateTime now, LocalDate today) {
        boolean started = fixtureRepository.findEarliestKickoff(season)
                .map(firstKickoff -> !firstKickoff.isAfter(now))
                .orElse(false);
        if (!started) {
            return false;
        }
        return fixtureRepository.existsBySeasonAndStatusNotIn(season, PLAYED_OR_CALLED_OFF)
                || (season.getEndDate() != null && !season.getEndDate().isBefore(today));
    }
}
