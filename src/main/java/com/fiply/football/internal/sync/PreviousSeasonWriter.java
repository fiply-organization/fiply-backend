package com.fiply.football.internal.sync;

import com.fiply.football.internal.domain.CleanSheetBacklogEntry;
import com.fiply.football.internal.domain.CleanSheetBacklogRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.SeasonTeamResult;
import com.fiply.football.internal.domain.SeasonTeamResultRepository;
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
    private final CleanSheetBacklogRepository backlogRepository;
    private final Clock clock;

    @Transactional
    public void completeHistory(long seasonId, List<SeasonTeamResults.Result> results,
                                List<SeasonTeamResults.PlayedMatch> cleanSheetBacklog, boolean lineupsCovered) {
        Season season = seasonRepository.findById(seasonId).orElseThrow();
        resultRepository.deleteBySeason(season);
        resultRepository.flush();
        resultRepository.saveAll(results.stream()
                .map(result -> SeasonTeamResult.of(season, result.teamApiId(), result.stage(), result.stageLabel(),
                        result.finalPlace()))
                .toList());
        if (!backlogRepository.existsBySeason(season)) {
            backlogRepository.saveAll(cleanSheetBacklog.stream()
                    .map(match -> CleanSheetBacklogEntry.of(season, match.fixtureApiId(), match.homeTeamApiId(),
                            match.awayTeamApiId(), match.homeGoals(), match.awayGoals()))
                    .toList());
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (lineupsCovered && !backlogRepository.existsBySeasonAndCountedAtIsNull(season)) {
            season.markCleanSheetsCounted(now);
        }
        season.markHistorySynced(now);
    }
}
