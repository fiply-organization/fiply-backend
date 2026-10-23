package com.fiply.football.internal;

import com.fiply.football.BracketRound;
import com.fiply.football.BracketTie;
import com.fiply.football.BracketView;
import com.fiply.football.FootballApi;
import com.fiply.football.KnockoutRound;
import com.fiply.football.TeamInfo;
import com.fiply.football.internal.domain.BracketPathRepository;
import com.fiply.football.internal.domain.BracketPathTie;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BracketPathsTest {

    private static final long LEAGUE = 2L;
    private static final int YEAR = 2025;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    BracketPathRepository bracketPathRepository;

    @Mock
    FootballApi footballApi;

    private BracketPaths bracketPaths;
    private Season season;

    @BeforeEach
    void setUp() {
        bracketPaths = new BracketPaths(seasonRepository, bracketPathRepository, footballApi);
        League league = League.fromApi(LEAGUE, "UEFA Champions League", "Cup", null, "World", null, null);
        season = Season.fromApi(league, YEAR, LocalDate.parse("2025-07-01"), LocalDate.parse("2026-05-30"), true);
        when(seasonRepository.findByLeague_ApiIdAndYear(LEAGUE, YEAR)).thenReturn(Optional.of(season));
    }

    private void bracketWithRoundOf16() {
        List<BracketTie> ties = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            ties.add(new BracketTie(100 + index, team(1 + 2L * index), team(2 + 2L * index), null, null, null, null,
                    null, List.of(), List.of()));
        }
        when(footballApi.bracket(LEAGUE, YEAR)).thenReturn(new BracketView(LEAGUE, YEAR, "25/26",
                List.of(new BracketRound(KnockoutRound.ROUND_OF_16, "Round of 16", 0, ties))));
    }

    private static TeamInfo team(long apiId) {
        return new TeamInfo(apiId, "Team " + apiId, null, null, false);
    }

    private static BracketPaths.Path path(KnockoutRound round, long... firstTeams) {
        List<BracketPaths.Pair> pairs = new ArrayList<>();
        for (long team : firstTeams) {
            pairs.add(new BracketPaths.Pair(team + 1, team));
        }
        return new BracketPaths.Path(round, pairs);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aPathMatchingTheDrawnRoundIsStoredInItsOrder() {
        bracketWithRoundOf16();

        bracketPaths.replace(LEAGUE, YEAR, path(KnockoutRound.ROUND_OF_16, 1, 9, 3, 11, 5, 13, 7, 15));

        verify(bracketPathRepository).deleteBySeason(season);
        ArgumentCaptor<List<BracketPathTie>> saved = ArgumentCaptor.forClass(List.class);
        verify(bracketPathRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(BracketPathTie::getPosition).containsExactly(0, 1, 2, 3, 4, 5, 6, 7);
        assertThat(saved.getValue()).extracting(BracketPathTie::getSecondTeamApiId)
                .containsExactly(1L, 9L, 3L, 11L, 5L, 13L, 7L, 15L);
        assertThat(saved.getValue()).extracting(BracketPathTie::getRound).containsOnly(KnockoutRound.ROUND_OF_16);
    }

    @Test
    void aTieThatIsNotAmongTheRoundsFixturesIsRejected() {
        bracketWithRoundOf16();

        assertThatThrownBy(() -> bracketPaths.replace(LEAGUE, YEAR, new BracketPaths.Path(KnockoutRound.ROUND_OF_16,
                List.of(new BracketPaths.Pair(1, 3), new BracketPaths.Pair(2, 4), new BracketPaths.Pair(5, 6),
                        new BracketPaths.Pair(7, 8), new BracketPaths.Pair(9, 10), new BracketPaths.Pair(11, 12),
                        new BracketPaths.Pair(13, 14), new BracketPaths.Pair(15, 16)))))
                .isInstanceOf(BracketPathRejectedException.class)
                .hasMessageContaining("1 and 3");
        verify(bracketPathRepository, never()).saveAll(any());
    }

    @Test
    void aPathMissingATieIsRejected() {
        bracketWithRoundOf16();

        assertThatThrownBy(() -> bracketPaths.replace(LEAGUE, YEAR,
                path(KnockoutRound.ROUND_OF_16, 1, 3, 5, 7, 9, 11, 13)))
                .isInstanceOf(BracketPathRejectedException.class)
                .hasMessageContaining("has 8 ties");
    }

    @Test
    void aTieListedTwiceIsRejected() {
        bracketWithRoundOf16();

        assertThatThrownBy(() -> bracketPaths.replace(LEAGUE, YEAR,
                path(KnockoutRound.ROUND_OF_16, 1, 3, 5, 7, 9, 11, 13, 1)))
                .isInstanceOf(BracketPathRejectedException.class)
                .hasMessageContaining("twice");
    }

    @Test
    void thePlayOffCannotStartAPath() {
        when(footballApi.bracket(LEAGUE, YEAR)).thenReturn(new BracketView(LEAGUE, YEAR, "25/26", List.of()));

        assertThatThrownBy(() -> bracketPaths.replace(LEAGUE, YEAR, path(KnockoutRound.PLAY_OFF, 1)))
                .isInstanceOf(BracketPathRejectedException.class)
                .hasMessageContaining("PLAY_OFF");
    }
}
