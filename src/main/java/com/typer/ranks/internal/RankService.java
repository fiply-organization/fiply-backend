package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import com.typer.ranks.internal.domain.PlayerRank;
import com.typer.ranks.internal.domain.PlayerRankRepository;
import com.typer.ranks.internal.domain.RankChange;
import com.typer.ranks.internal.domain.RankChangeRepository;
import com.typer.ranks.internal.port.CurrentUserPort;
import com.typer.ranks.internal.port.PlayerFormPort;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RankService {

    private static final int HISTORY_LIMIT = 50;

    private final PlayerRankRepository rankRepository;
    private final RankChangeRepository changeRepository;
    private final PlayerFormPort playerFormPort;
    private final CurrentUserPort currentUserPort;
    private final RankLadder ladder;
    private final Clock clock;

    @Transactional
    public void recalculate(UUID userId) {
        rankRepository.lockPlayer(userId);
        List<PlayerFormPort.SettledBet> window = playerFormPort.recentSettledBets(userId, ladder.windowSize());
        int rating = window.stream().mapToInt(PlayerFormPort.SettledBet::points).sum();
        int won = (int) window.stream().filter(PlayerFormPort.SettledBet::won).count();
        RankLadder.Standing standing = ladder.standingFor(window.size(), rating);
        OffsetDateTime now = OffsetDateTime.now(clock);

        Optional<PlayerRank> current = rankRepository.findById(userId);
        if (current.isEmpty()) {
            rankRepository.save(PlayerRank.first(userId, standing.tier(), standing.rating(), window.size(), won, now));
            if (standing.tier().isRanked()) {
                changeRepository.save(RankChange.record(userId, null, standing.tier(), standing.rating(), now));
            }
            return;
        }
        PlayerRank rank = current.get();
        RankTier previous = rank.getTier();
        if (!rank.isAt(standing.tier())) {
            changeRepository.save(RankChange.record(userId, previous, standing.tier(), standing.rating(), now));
        }
        rank.update(standing.tier(), standing.rating(), window.size(), won, now);
    }

    @Transactional(readOnly = true)
    public RankView myRank() {
        return rankOf(currentUserPort.currentUserId());
    }

    @Transactional(readOnly = true)
    public RankView rankOf(UUID userId) {
        return rankRepository.findById(userId)
                .map(rank -> view(rank, ladder.standingFor(rank.getSettledPredictions(), rank.getRating())))
                .orElseGet(() -> view(null, ladder.standingFor(0, 0)));
    }

    @Transactional(readOnly = true)
    public List<RankHistoryEntry> myHistory() {
        return historyOf(currentUserPort.currentUserId());
    }

    @Transactional(readOnly = true)
    public List<RankHistoryEntry> historyOf(UUID userId) {
        List<RankChange> changes = changeRepository.findByUserIdOrderByChangedAtDescIdDesc(
                userId, Limit.of(HISTORY_LIMIT));
        return changes.stream()
                .map(change -> new RankHistoryEntry(change.getPreviousTier(), change.getTier(),
                        direction(change), change.getRating(), change.getChangedAt()))
                .toList();
    }

    @Transactional
    public void forget(UUID userId) {
        changeRepository.deleteByUserId(userId);
        rankRepository.deleteById(userId);
    }

    private static RankDirection direction(RankChange change) {
        if (change.getPreviousTier() == null || change.getPreviousTier() == RankTier.UNRANKED) {
            return RankDirection.FIRST;
        }
        return change.getTier().ordinal() > change.getPreviousTier().ordinal()
                ? RankDirection.UP
                : RankDirection.DOWN;
    }

    private static RankView view(PlayerRank rank, RankLadder.Standing standing) {
        return new RankView(
                standing.tier(),
                standing.rating(),
                new RankView.Progress(standing.progress(), standing.target()),
                rank == null ? 0 : rank.getSettledPredictions(),
                rank == null ? null : accuracy(rank),
                rank == null ? null : rank.getChangedAt());
    }

    private static Double accuracy(PlayerRank rank) {
        if (rank.getSettledPredictions() == 0) {
            return null;
        }
        return (double) rank.getWonPredictions() / rank.getSettledPredictions();
    }
}
