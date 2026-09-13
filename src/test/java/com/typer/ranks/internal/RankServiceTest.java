package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import com.typer.ranks.internal.domain.PlayerRank;
import com.typer.ranks.internal.domain.PlayerRankRepository;
import com.typer.ranks.internal.domain.RankChange;
import com.typer.ranks.internal.domain.RankChangeRepository;
import com.typer.ranks.internal.port.CurrentUserPort;
import com.typer.ranks.internal.port.PlayerFormPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RankServiceTest {

    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant NOW = Instant.parse("2026-08-22T10:00:00Z");
    private static final RankProperties PROPERTIES = new RankProperties(50, 10, 120, 1.6);

    @Mock
    PlayerRankRepository rankRepository;
    @Mock
    RankChangeRepository changeRepository;
    @Mock
    PlayerFormPort playerFormPort;
    @Mock
    CurrentUserPort currentUserPort;

    RankService service;
    RankLadder ladder;

    @BeforeEach
    void setUp() {
        ladder = new RankLadder(PROPERTIES);
        service = new RankService(rankRepository, changeRepository, playerFormPort, currentUserPort, ladder,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void windowOf(int settledBets, int pointsEach) {
        when(playerFormPort.recentSettledBets(PLAYER, 50))
                .thenReturn(Collections.nCopies(settledBets,
                        new PlayerFormPort.SettledBet(pointsEach, pointsEach > 0)));
    }

    private PlayerRank existing(RankTier tier, int rating, int settled) {
        return PlayerRank.first(PLAYER, tier, rating, settled, settled, OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
    }

    @Test
    void accuracyIsCountedOverTheSameWindowTheRatingIsReadFrom() {
        when(playerFormPort.recentSettledBets(PLAYER, 50)).thenReturn(List.of(
                new PlayerFormPort.SettledBet(3, true),
                new PlayerFormPort.SettledBet(1, true),
                new PlayerFormPort.SettledBet(0, false),
                new PlayerFormPort.SettledBet(0, false)));
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.empty());
        ArgumentCaptor<PlayerRank> stored = ArgumentCaptor.forClass(PlayerRank.class);

        service.recalculate(PLAYER);

        verify(rankRepository).save(stored.capture());
        assertThat(stored.getValue().getSettledPredictions()).isEqualTo(4);
        assertThat(stored.getValue().getWonPredictions())
                .as("points alone cannot tell a hit from a miss once a ruleset is allowed to pay zero")
                .isEqualTo(2);
        assertThat(stored.getValue().getRating()).isEqualTo(4);
    }

    @Test
    void aPlayerWithNothingSettledHasNoAccuracyRatherThanZeroPercent() {
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.empty());

        RankView view = service.rankOf(PLAYER);

        assertThat(view.accuracy())
                .as("no settled bets is not the same as no hits, and the card hides the number")
                .isNull();
    }

    @Test
    void theFirstRankIsRecordedAsTheStartOfTheClimb() {
        windowOf(20, 3);
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.empty());

        service.recalculate(PLAYER);

        ArgumentCaptor<RankChange> change = ArgumentCaptor.forClass(RankChange.class);
        verify(changeRepository).save(change.capture());
        assertThat(change.getValue().getPreviousTier()).isNull();
        assertThat(change.getValue().getTier().isRanked()).isTrue();
        verify(rankRepository).save(any(PlayerRank.class));
    }

    @Test
    void aPlayerWithTooFewSettledBetsIsStoredWithoutAHistoryRow() {
        windowOf(4, 3);
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.empty());

        service.recalculate(PLAYER);

        verify(rankRepository).save(any(PlayerRank.class));
        verify(changeRepository, never()).save(any(RankChange.class));
    }

    @Test
    void climbingATierLeavesARowBehind() {
        windowOf(50, 3);
        PlayerRank rank = existing(RankTier.BRONZE_2, 10, 50);
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.of(rank));

        service.recalculate(PLAYER);

        ArgumentCaptor<RankChange> change = ArgumentCaptor.forClass(RankChange.class);
        verify(changeRepository).save(change.capture());
        assertThat(change.getValue().getPreviousTier()).isEqualTo(RankTier.BRONZE_2);
        assertThat(change.getValue().getTier()).isEqualTo(RankTier.MASTER);
        assertThat(rank.getTier()).isEqualTo(RankTier.MASTER);
    }

    @Test
    void aWeakRunIsRecordedJustTheSame() {
        windowOf(50, 0);
        PlayerRank rank = existing(RankTier.GOLD_1, 60, 50);
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.of(rank));

        service.recalculate(PLAYER);

        ArgumentCaptor<RankChange> change = ArgumentCaptor.forClass(RankChange.class);
        verify(changeRepository).save(change.capture());
        assertThat(change.getValue().getTier())
                .as("a window of misses drops the player, and the history says so")
                .isEqualTo(RankTier.BRONZE_1);
    }

    @Test
    void stayingInTheSameTierWritesNothingToTheHistory() {
        windowOf(50, 0);
        PlayerRank rank = existing(RankTier.BRONZE_1, 0, 50);
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.of(rank));

        service.recalculate(PLAYER);

        verify(changeRepository, never()).save(any(RankChange.class));
        assertThat(rank.getUpdatedAt()).isNotNull();
    }

    @Test
    void historyComesBackNewestFirstWithADirectionOnEveryStep() {
        when(currentUserPort.currentUserId()).thenReturn(PLAYER);
        OffsetDateTime when = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
        when(changeRepository.findByUserIdOrderByChangedAtDescIdDesc(any(), any())).thenReturn(List.of(
                RankChange.record(PLAYER, RankTier.SILVER_1, RankTier.BRONZE_5, 30, when),
                RankChange.record(PLAYER, RankTier.BRONZE_5, RankTier.SILVER_1, 35, when.minusDays(2)),
                RankChange.record(PLAYER, null, RankTier.BRONZE_1, 5, when.minusDays(9))));

        List<RankHistoryEntry> history = service.myHistory();

        assertThat(history).extracting(RankHistoryEntry::direction)
                .containsExactly(RankDirection.DOWN, RankDirection.UP, RankDirection.FIRST);
    }

    @Test
    void steppingOffUnrankedReadsAsTheFirstRankNotAsAPromotion() {
        when(currentUserPort.currentUserId()).thenReturn(PLAYER);
        OffsetDateTime when = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
        when(changeRepository.findByUserIdOrderByChangedAtDescIdDesc(any(), any())).thenReturn(List.of(
                RankChange.record(PLAYER, RankTier.UNRANKED, RankTier.BRONZE_1, 6, when)));

        assertThat(service.myHistory())
                .as("the tenth settled bet promotes from UNRANKED, which is entering the ladder")
                .extracting(RankHistoryEntry::direction)
                .containsExactly(RankDirection.FIRST);
    }

    @Test
    void theTenthSettledBetIsRecordedAsEnteringTheLadder() {
        windowOf(10, 0);
        PlayerRank unranked = existing(RankTier.UNRANKED, 0, 9);
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.of(unranked));

        service.recalculate(PLAYER);

        ArgumentCaptor<RankChange> change = ArgumentCaptor.forClass(RankChange.class);
        verify(changeRepository).save(change.capture());
        assertThat(change.getValue().getPreviousTier())
                .as("this is the path a real player walks, one settled bet at a time, "
                        + "so the first row carries UNRANKED rather than nothing")
                .isEqualTo(RankTier.UNRANKED);
        assertThat(change.getValue().getTier()).isEqualTo(RankTier.BRONZE_1);
    }

    @Test
    void aDeletedAccountLeavesNoRankBehind() {
        service.forget(PLAYER);

        verify(changeRepository).deleteByUserId(PLAYER);
        verify(rankRepository).deleteById(PLAYER);
    }

    @Test
    void anUnknownPlayerReadsAsUnranked() {
        when(currentUserPort.currentUserId()).thenReturn(PLAYER);
        when(rankRepository.findById(PLAYER)).thenReturn(Optional.empty());

        RankView view = service.myRank();

        assertThat(view.tier()).isEqualTo(RankTier.UNRANKED);
        assertThat(view.settledPredictions()).isZero();
        assertThat(view.changedAt()).isNull();
    }
}
