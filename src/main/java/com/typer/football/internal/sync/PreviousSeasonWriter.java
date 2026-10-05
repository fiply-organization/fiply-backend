package com.typer.football.internal.sync;

import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.football.internal.domain.SeasonTeamResult;
import com.typer.football.internal.domain.SeasonTeamResultRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
class PreviousSeasonWriter {

    private final SeasonRepository seasonRepository;
    private final SeasonTeamResultRepository resultRepository;
    private final Clock clock;

    @Transactional
    public void completeHistory(long seasonId, List<SeasonTeamResults.Result> results) {
        Season season = seasonRepository.findById(seasonId).orElseThrow();
        resultRepository.deleteBySeason(season);
        resultRepository.flush();
        resultRepository.saveAll(results.stream()
                .map(result -> SeasonTeamResult.of(season, result.teamApiId(), result.stage(), result.stageLabel(),
                        result.finalPlace()))
                .toList());
        season.markHistorySynced(OffsetDateTime.now(clock));
    }
}
