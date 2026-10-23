package com.fiply.football.internal;

import com.fiply.football.BracketRound;
import com.fiply.football.BracketTie;
import com.fiply.football.KnockoutRound;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BracketPathLayout {

    private static final List<KnockoutRound> LADDER = List.of(KnockoutRound.ROUND_OF_128, KnockoutRound.ROUND_OF_64,
            KnockoutRound.ROUND_OF_32, KnockoutRound.ROUND_OF_16, KnockoutRound.QUARTER_FINALS,
            KnockoutRound.SEMI_FINALS, KnockoutRound.FINAL);
    private static final Map<KnockoutRound, String> LABELS = Map.of(
            KnockoutRound.ROUND_OF_64, "Round of 64",
            KnockoutRound.ROUND_OF_32, "Round of 32",
            KnockoutRound.ROUND_OF_16, "Round of 16",
            KnockoutRound.QUARTER_FINALS, "Quarter-finals",
            KnockoutRound.SEMI_FINALS, "Semi-finals",
            KnockoutRound.FINAL, "Final");

    private BracketPathLayout() {
    }

    static boolean startsAPath(KnockoutRound round) {
        return LADDER.contains(round) && round != KnockoutRound.FINAL;
    }

    static int tieCount(KnockoutRound round) {
        return 1 << (LADDER.size() - 1 - LADDER.indexOf(round));
    }

    static List<BracketRound> apply(List<BracketRound> rounds, KnockoutRound pathRound, List<Set<Long>> pairs) {
        int at = indexOf(rounds, pathRound);
        if (at < 0 || pairs.isEmpty()) {
            return rounds;
        }
        List<BracketRound> laid = new ArrayList<>(rounds);
        List<Set<Long>> slots = pairs;
        List<BracketTie> children = List.of();
        for (KnockoutRound code = pathRound; ; code = LADDER.get(LADDER.indexOf(code) + 1)) {
            int existing = indexOf(laid, code);
            List<BracketTie> placed = place(code, existing < 0 ? List.of() : laid.get(existing).ties(), slots, children);
            if (existing < 0) {
                at = insertionPoint(laid, at);
                laid.add(at, new BracketRound(code, LABELS.get(code), 0, placed));
            } else {
                at = existing;
                BracketRound round = laid.get(existing);
                laid.set(existing, new BracketRound(code, round.label(), round.order(), placed));
            }
            if (code == KnockoutRound.FINAL || slots.size() < 2) {
                break;
            }
            children = placed.subList(0, slots.size());
            slots = merged(slots);
        }
        List<BracketRound> ordered = new ArrayList<>(laid.size());
        for (BracketRound round : laid) {
            ordered.add(new BracketRound(round.code(), round.label(), ordered.size(), round.ties()));
        }
        return List.copyOf(ordered);
    }

    private static List<BracketTie> place(KnockoutRound code, List<BracketTie> ties, List<Set<Long>> slots,
                                          List<BracketTie> children) {
        List<BracketTie> remaining = new ArrayList<>(ties);
        List<BracketTie> placed = new ArrayList<>(slots.size());
        for (int slot = 0; slot < slots.size(); slot++) {
            Set<Long> teams = slots.get(slot);
            BracketTie drawn = remaining.stream()
                    .filter(tie -> tie.home() != null && tie.away() != null
                            && teams.contains(tie.home().apiId()) && teams.contains(tie.away().apiId()))
                    .findFirst()
                    .orElse(null);
            if (drawn != null) {
                remaining.remove(drawn);
                placed.add(drawn);
            } else {
                placed.add(undrawn(code, slot, children.isEmpty() ? List.of()
                        : List.of(children.get(2 * slot).id(), children.get(2 * slot + 1).id())));
            }
        }
        placed.addAll(remaining);
        return List.copyOf(placed);
    }

    private static BracketTie undrawn(KnockoutRound code, int slot, List<Long> feeders) {
        return new BracketTie(-(code.ordinal() * 1000L + slot + 1), null, null, null, null, null, null, null,
                List.of(), feeders);
    }

    private static List<Set<Long>> merged(List<Set<Long>> slots) {
        List<Set<Long>> next = new ArrayList<>(slots.size() / 2);
        for (int slot = 0; slot + 1 < slots.size(); slot += 2) {
            Set<Long> teams = new HashSet<>(slots.get(slot));
            teams.addAll(slots.get(slot + 1));
            next.add(Set.copyOf(teams));
        }
        return next;
    }

    private static int insertionPoint(List<BracketRound> rounds, int after) {
        int index = after + 1;
        while (index < rounds.size() && rounds.get(index).code() == KnockoutRound.THIRD_PLACE) {
            index++;
        }
        return index;
    }

    private static int indexOf(List<BracketRound> rounds, KnockoutRound code) {
        for (int index = 0; index < rounds.size(); index++) {
            if (rounds.get(index).code() == code) {
                return index;
            }
        }
        return -1;
    }
}
