package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.domain.CleanSheetBacklogEntry;
import com.fiply.football.internal.domain.CleanSheetBacklogRepository;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
class CleanSheetBackfillWriter {

    static final int MAX_ATTEMPTS = 3;

    private final CleanSheetBacklogRepository backlogRepository;
    private final PlayerStatisticRepository playerStatisticRepository;
    private final Clock clock;

    @Transactional
    public void count(long entryId, List<LineupDto> lineups) {
        CleanSheetBacklogEntry entry = backlogRepository.findById(entryId).orElseThrow();
        if (entry.getCountedAt() != null) {
            return;
        }
        Optional<LineupDto> home = startersOf(lineups, entry.getHomeTeamApiId());
        Optional<LineupDto> away = startersOf(lineups, entry.getAwayTeamApiId());
        if (home.isEmpty() || away.isEmpty()) {
            failed(entry, "the provider sent no starting eleven for both sides");
            return;
        }
        int missing = credit(entry, home.get()) + credit(entry, away.get());
        if (missing > 0) {
            log.info("Fixture apiId={}: {} starters with a clean sheet have no statistics row in that season, "
                    + "usually a mid-season transfer; their clean sheet is not counted", entry.getFixtureApiId(), missing);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        entry.markCounted(now);
        closeSeasonIfDone(entry.getSeason(), now);
    }

    @Transactional
    public void failed(long entryId, String reason) {
        backlogRepository.findById(entryId)
                .filter(entry -> entry.getCountedAt() == null)
                .ifPresent(entry -> failed(entry, reason));
    }

    private void failed(CleanSheetBacklogEntry entry, String reason) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (entry.failedAttempt(MAX_ATTEMPTS, now)) {
            log.warn("Fixture apiId={} skipped for clean sheets after {} attempts ({}); its starters' clean sheets "
                    + "are not counted", entry.getFixtureApiId(), MAX_ATTEMPTS, reason);
            closeSeasonIfDone(entry.getSeason(), now);
        }
    }

    private int credit(CleanSheetBacklogEntry entry, LineupDto lineup) {
        long teamApiId = lineup.team().id();
        Integer conceded = entry.concededBy(teamApiId);
        if (conceded == null || conceded != 0) {
            return 0;
        }
        long seasonId = entry.getSeason().getId();
        return (int) lineup.startXI().stream()
                .map(LineupDto.PlayerSlot::player)
                .filter(Objects::nonNull)
                .map(LineupDto.PlayerSlot.Player::id)
                .filter(Objects::nonNull)
                .filter(playerApiId -> playerStatisticRepository.addCleanSheet(seasonId, teamApiId, playerApiId) == 0)
                .count();
    }

    private void closeSeasonIfDone(Season season, OffsetDateTime now) {
        backlogRepository.flush();
        if (!backlogRepository.existsBySeasonAndCountedAtIsNull(season)) {
            season.markCleanSheetsCounted(now);
        }
    }

    private static Optional<LineupDto> startersOf(List<LineupDto> lineups, long teamApiId) {
        return lineups.stream()
                .filter(lineup -> lineup.team() != null && Objects.equals(lineup.team().id(), teamApiId))
                .filter(lineup -> lineup.startXI() != null && !lineup.startXI().isEmpty())
                .findFirst();
    }
}
