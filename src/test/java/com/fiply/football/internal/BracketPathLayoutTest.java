package com.fiply.football.internal;

import com.fiply.football.BracketRound;
import com.fiply.football.BracketTie;
import com.fiply.football.KnockoutRound;
import com.fiply.football.TeamInfo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class BracketPathLayoutTest {

    private static BracketTie tie(long id, long home, long away, List<Long> feeders) {
        return new BracketTie(id, team(home), team(away), null, null, null, null, null, List.of(), feeders);
    }

    private static TeamInfo team(long apiId) {
        return new TeamInfo(apiId, "Team " + apiId, null, null, false);
    }

    private static List<BracketTie> roundOf16() {
        List<BracketTie> ties = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            ties.add(tie(100 + index, 1 + 2L * index, 2 + 2L * index, List.of()));
        }
        return ties;
    }

    private static List<Set<Long>> pathOf(long... firstTeams) {
        List<Set<Long>> pairs = new ArrayList<>();
        for (long team : firstTeams) {
            pairs.add(Set.of(team, team + 1));
        }
        return pairs;
    }

    private static List<Long> ids(BracketRound round) {
        return round.ties().stream().map(BracketTie::id).toList();
    }

    @Test
    void theRoundOf16DrawLaysOutEveryLaterRoundAsTiesNotDrawnYet() {
        List<BracketRound> rounds = List.of(new BracketRound(KnockoutRound.ROUND_OF_16, "Round of 16", 0, roundOf16()));

        List<BracketRound> laid = BracketPathLayout.apply(rounds, KnockoutRound.ROUND_OF_16,
                pathOf(1, 9, 3, 11, 5, 13, 7, 15));

        assertThat(laid).extracting(BracketRound::code).containsExactly(KnockoutRound.ROUND_OF_16,
                KnockoutRound.QUARTER_FINALS, KnockoutRound.SEMI_FINALS, KnockoutRound.FINAL);
        assertThat(laid).extracting(BracketRound::order).containsExactly(0, 1, 2, 3);
        assertThat(laid).extracting(BracketRound::label)
                .containsExactly("Round of 16", "Quarter-finals", "Semi-finals", "Final");
        assertThat(ids(laid.get(0))).as("the round of 16 in bracket order")
                .containsExactly(100L, 104L, 101L, 105L, 102L, 106L, 103L, 107L);
        BracketRound quarters = laid.get(1);
        assertThat(quarters.ties()).allSatisfy(tie -> {
            assertThat(tie.id()).isNegative();
            assertThat(tie.home()).isNull();
            assertThat(tie.away()).isNull();
            assertThat(tie.legs()).isEmpty();
        });
        assertThat(quarters.ties()).extracting(BracketTie::feeders).containsExactly(
                List.of(100L, 104L), List.of(101L, 105L), List.of(102L, 106L), List.of(103L, 107L));
        assertThat(laid.get(2).ties()).extracting(BracketTie::feeders)
                .containsExactly(ids(quarters).subList(0, 2), ids(quarters).subList(2, 4));
        assertThat(laid.get(3).ties()).singleElement()
                .extracting(BracketTie::feeders).isEqualTo(ids(laid.get(2)));
        assertThat(laid.stream().flatMap(round -> round.ties().stream()).map(BracketTie::id).distinct())
                .hasSize(15);
    }

    @Test
    void aQuarterFinalTheProviderHasAddedTakesItsPlaceAmongTheTiesNotDrawnYet() {
        List<BracketTie> sixteen = roundOf16();
        BracketTie drawnQuarter = tie(200, 13, 6, List.of(106L, 102L));
        List<BracketRound> rounds = List.of(
                new BracketRound(KnockoutRound.ROUND_OF_16, "Round of 16", 0, sixteen),
                new BracketRound(KnockoutRound.QUARTER_FINALS, "Quarter-finals", 1, List.of(drawnQuarter)));

        List<BracketRound> laid = BracketPathLayout.apply(rounds, KnockoutRound.ROUND_OF_16,
                pathOf(1, 9, 3, 11, 5, 13, 7, 15));

        BracketRound quarters = laid.get(1);
        assertThat(quarters.ties()).hasSize(4);
        assertThat(quarters.ties().get(2)).isSameAs(drawnQuarter);
        assertThat(quarters.ties()).filteredOn(tie -> tie.id() < 0).hasSize(3);
        assertThat(laid.get(2).ties().get(1).feeders())
                .containsExactly(quarters.ties().get(2).id(), quarters.ties().get(3).id());
    }

    @Test
    void thePlayOffBeforeThePathAndTheThirdPlaceMatchKeepTheirPlaces() {
        List<BracketRound> rounds = List.of(
                new BracketRound(KnockoutRound.PLAY_OFF, "Round of 32", 0, List.of(tie(50, 1, 99, List.of()))),
                new BracketRound(KnockoutRound.QUARTER_FINALS, "Quarter-finals", 1, List.of(
                        tie(300, 1, 3, List.of()), tie(301, 5, 7, List.of()),
                        tie(302, 9, 11, List.of()), tie(303, 13, 15, List.of()))),
                new BracketRound(KnockoutRound.SEMI_FINALS, "Semi-finals", 2, List.of(
                        tie(400, 1, 5, List.of(300L, 301L)), tie(401, 9, 13, List.of(302L, 303L)))),
                new BracketRound(KnockoutRound.THIRD_PLACE, "3rd Place Final", 3, List.of(
                        tie(500, 5, 13, List.of(400L, 401L)))));

        List<BracketRound> laid = BracketPathLayout.apply(rounds, KnockoutRound.QUARTER_FINALS, List.of(
                Set.of(1L, 3L), Set.of(5L, 7L), Set.of(9L, 11L), Set.of(13L, 15L)));

        assertThat(laid).extracting(BracketRound::code).containsExactly(KnockoutRound.PLAY_OFF,
                KnockoutRound.QUARTER_FINALS, KnockoutRound.SEMI_FINALS, KnockoutRound.THIRD_PLACE,
                KnockoutRound.FINAL);
        assertThat(laid).extracting(BracketRound::order).containsExactly(0, 1, 2, 3, 4);
        assertThat(laid.get(4).ties()).singleElement()
                .extracting(BracketTie::feeders).isEqualTo(List.of(400L, 401L));
    }

    @Test
    void aPathForARoundTheBracketDoesNotHoldChangesNothing() {
        List<BracketRound> rounds = List.of(new BracketRound(KnockoutRound.ROUND_OF_16, "Round of 16", 0, roundOf16()));

        assertThat(BracketPathLayout.apply(rounds, KnockoutRound.QUARTER_FINALS, pathOf(1, 3, 5, 7)))
                .isSameAs(rounds);
    }

    @Test
    void theRoundsAPathCanStartAtAndTheirSizes() {
        assertThat(BracketPathLayout.startsAPath(KnockoutRound.ROUND_OF_16)).isTrue();
        assertThat(BracketPathLayout.startsAPath(KnockoutRound.SEMI_FINALS)).isTrue();
        assertThat(BracketPathLayout.startsAPath(KnockoutRound.PLAY_OFF)).isFalse();
        assertThat(BracketPathLayout.startsAPath(KnockoutRound.FINAL)).isFalse();
        assertThat(BracketPathLayout.startsAPath(KnockoutRound.OTHER)).isFalse();
        assertThat(BracketPathLayout.tieCount(KnockoutRound.ROUND_OF_32)).isEqualTo(16);
        assertThat(BracketPathLayout.tieCount(KnockoutRound.ROUND_OF_16)).isEqualTo(8);
        assertThat(BracketPathLayout.tieCount(KnockoutRound.SEMI_FINALS)).isEqualTo(2);
    }
}
