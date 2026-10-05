package com.typer.football.internal.sync;

import com.typer.football.internal.client.dto.fixture.LineupDto;
import com.typer.football.internal.domain.CleanSheetBacklogEntry;
import com.typer.football.internal.domain.CleanSheetBacklogRepository;
import com.typer.football.internal.domain.PlayerStatisticRepository;
import com.typer.football.internal.domain.Season;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

@Component
@RequiredArgsConstructor
class CleanSheetBackfillWriter {

    private final CleanSheetBacklogRepository backlogRepository;
    private final PlayerStatisticRepository playerStatisticRepository;
    private final Clock clock;

    @Transactional
    public void count(long entryId, List<LineupDto> lineups) {
        CleanSheetBacklogEntry entry = backlogRepository.findById(entryId).orElseThrow();
        if (entry.getCountedAt() != null) {
            return;
        }
        Season season = entry.getSeason();
        for (LineupDto lineup : lineups) {
            if (lineup.team() == null || lineup.team().id() == null || lineup.startXI() == null) {
                continue;
            }
            Integer conceded = entry.concededBy(lineup.team().id());
            if (conceded == null || conceded != 0) {
                continue;
            }
            lineup.startXI().stream()
                    .map(LineupDto.PlayerSlot::player)
                    .filter(Objects::nonNull)
                    .map(LineupDto.PlayerSlot.Player::id)
                    .filter(Objects::nonNull)
                    .forEach(playerApiId -> playerStatisticRepository.addCleanSheet(
                            season.getId(), lineup.team().id(), playerApiId));
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        entry.markCounted(now);
        backlogRepository.flush();
        if (!backlogRepository.existsBySeasonAndCountedAtIsNull(season)) {
            season.markCleanSheetsCounted(now);
        }
    }
}
