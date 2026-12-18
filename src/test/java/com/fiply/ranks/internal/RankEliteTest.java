package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.domain.PlayerRankSeason;
import com.fiply.ranks.internal.domain.PlayerRankSeasonRepository;
import com.fiply.ranks.internal.domain.RankEliteCut;
import com.fiply.ranks.internal.domain.RankEliteCutRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RankEliteTest {

    private static final RankSeason SPRING = new RankSeason(RankSeason.Kind.SPRING, 2027, LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 6, 14));

    private final PlayerRankSeasonRepository playerSeasons = mock(PlayerRankSeasonRepository.class);
    private final RankEliteCutRepository cuts = mock(RankEliteCutRepository.class);
    private final RankService rankService = mock(RankService.class);
    private final RankCalendar calendar = mock(RankCalendar.class);
    private final RankElite elite = new RankElite(playerSeasons, cuts, rankService, calendar,
            RankEngineTest.properties(-10.0, 2), Clock.fixed(Instant.parse("2027-03-01T09:00:00Z"), ZoneOffset.UTC));

    private static PlayerRankSeason inPool(RankTier tier) {
        PlayerRankSeason row = PlayerRankSeason.of(UUID.randomUUID(), RankSport.STORED_FOOTBALL, SPRING.key());
        row.apply(new PlayerRankSeason.Snapshot(80, tier, RankEngine.indexOf(tier), 100, 50.0, 0, 50, 0.5, 20.0,
                tier, null, null, null), null);
        return row;
    }

    @Test
    void theTopOfThePoolIsFiplyEliteAndOnlyThePlayersWhoseSideChangedAreMoved() {
        PlayerRankSeason stays = inPool(RankTier.MASTER);
        PlayerRankSeason climbs = inPool(RankTier.DIAMOND_5);
        PlayerRankSeason overtaken = inPool(RankTier.MASTER);
        PlayerRankSeason waits = inPool(RankTier.DIAMOND_5);
        when(calendar.today()).thenReturn(LocalDate.of(2027, 3, 1));
        when(calendar.seasonOn(any())).thenReturn(Optional.of(SPRING));
        when(playerSeasons.elitePool(RankSport.STORED_FOOTBALL, SPRING.key()))
                .thenReturn(List.of(stays, climbs, overtaken, waits));

        assertThat(elite.cut()).isEqualTo(2);

        ArgumentCaptor<RankEliteCut> saved = ArgumentCaptor.forClass(RankEliteCut.class);
        verify(cuts, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(RankEliteCut::getUserId, RankEliteCut::isElite)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(climbs.getUserId(), true),
                        org.assertj.core.groups.Tuple.tuple(overtaken.getUserId(), false));
        verify(rankService).recalculate(climbs.getUserId());
        verify(rankService).recalculate(overtaken.getUserId());
        verify(rankService, never()).recalculate(stays.getUserId());
        verify(rankService, never()).recalculate(waits.getUserId());
    }

    @Test
    void thereIsNoCheckDuringTheBreak() {
        when(calendar.today()).thenReturn(LocalDate.of(2027, 7, 1));
        when(calendar.seasonOn(any())).thenReturn(Optional.empty());

        assertThat(elite.cut()).isZero();

        verify(playerSeasons, never()).elitePool(any(), any());
    }
}
