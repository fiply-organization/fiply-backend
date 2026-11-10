package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Season;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class SeasonProgress {

    public static final Set<FixtureStatus> STILL_TO_PLAY =
            Set.of(FixtureStatus.UPCOMING, FixtureStatus.LIVE, FixtureStatus.POSTPONED);
    static final Period SETTLING_AFTER_END = Period.ofDays(7);

    private final FixtureRepository fixtureRepository;
    private final Clock clock;

    public boolean concluded(Season season) {
        LocalDate endDate = season.getEndDate();
        return endDate != null
                && endDate.plus(SETTLING_AFTER_END).isBefore(LocalDate.now(clock))
                && !fixtureRepository.existsBySeasonAndStatusIn(season, STILL_TO_PLAY);
    }

    public Set<Long> teamsStillToPlay(Season season) {
        return fixtureRepository.findTeamApiIdsWithFixtureIn(season, STILL_TO_PLAY);
    }
}
