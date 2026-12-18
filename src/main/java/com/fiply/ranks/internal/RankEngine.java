package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import com.fiply.shared.game.BetType;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
class RankEngine {

    static final int LEGEND = rankedTiers().size() - 1;

    private final RankProperties p;

    RankEngine(RankProperties properties) {
        this.p = properties;
    }

    static List<RankTier> rankedTiers() {
        return Arrays.stream(RankTier.values()).filter(RankTier::isRanked).toList();
    }

    static RankTier tierOf(Integer index) {
        return index == null ? RankTier.UNRANKED : rankedTiers().get(index);
    }

    static Integer indexOf(RankTier tier) {
        return tier == null || !tier.isRanked() ? null : rankedTiers().indexOf(tier);
    }

    int minPredictions() {
        return p.minPredictions();
    }

    int windowSize() {
        return p.windowSize();
    }

    Result replay(List<Bet> bets, ZoneId zone, Integer previousSeasonDivision, List<EliteCut> cuts) {
        Deque<Bet> window = new ArrayDeque<>();
        Deque<EliteCut> pendingCuts = new ArrayDeque<>(cuts);
        long points = 0;
        long max = 0;
        long expected = 0;
        int count = 0;
        Integer division = null;
        double bar = 0.0;
        int shield = 0;
        int sincePlacement = 0;
        double previousForm = 0.0;
        Integer peak = null;
        OffsetDateTime changedAt = null;
        Double accuracy = null;
        Double form = null;
        Double elitePoints = null;
        UUID lastBetId = null;
        List<Change> changes = new ArrayList<>();
        Map<LocalDate, Day> days = new LinkedHashMap<>();
        int placementCap = indexOf(p.placementMaxTier());
        boolean carriedOver = previousSeasonDivision != null;
        int placementAt = carriedOver ? 1 : p.minPredictions();

        for (int next = 0; next <= bets.size(); next++) {
            Bet bet = next < bets.size() ? bets.get(next) : null;
            while (!pendingCuts.isEmpty() && (bet == null || !pendingCuts.peekFirst().at().isAfter(bet.settledAt()))) {
                EliteCut cut = pendingCuts.removeFirst();
                if (elitePoints == null || cut.elite() == (division == LEGEND)) {
                    continue;
                }
                int from = division;
                division = cut.elite() ? LEGEND : LEGEND - 1;
                shield = cut.elite() ? p.promotionShieldBets() : shield;
                changes.add(new Change(from, division, cut.elite() ? RankDirection.UP : RankDirection.DOWN, bar, bar,
                        lastBetId, cut.at()));
                changedAt = cut.at();
                peak = Math.max(peak, division);
                LocalDate cutDay = cut.at().atZoneSameInstant(zone).toLocalDate();
                days.put(cutDay, new Day(cutDay, count, division, bar, accuracy));
            }
            if (bet == null) {
                break;
            }
            count++;
            window.addLast(bet);
            points += bet.points();
            max += bet.max();
            expected += bet.max() * p.baseline(bet.type());
            double entering = (points * 10000.0 - expected) / max / 100.0;
            if (window.size() > p.windowSize()) {
                Bet out = window.removeFirst();
                points -= out.points();
                max -= out.max();
                expected -= out.max() * p.baseline(out.type());
            }
            double z = (points * 10000.0 - expected) / max / 100.0;
            double acc = (double) points / max;

            if (count == placementAt) {
                division = carriedOver
                        ? Math.max(0, previousSeasonDivision - p.carryOverDivisions())
                        : clamp((int) Math.floor((p.placementShrink() * z - p.targetMin()) / p.targetStep()), 0,
                                placementCap);
                bar = p.placementBar();
                shield = 0;
                sincePlacement = 0;
                changes.add(new Change(null, division, RankDirection.FIRST, null, bar, bet.id(), bet.settledAt()));
                changedAt = bet.settledAt();
            } else if (count > placementAt) {
                sincePlacement++;
                double boost = 1 + p.driftBoost() * Math.max(0, 1 - sincePlacement / (double) p.driftBoostBets());
                double expectedForm = p.targetMin() + p.targetStep() * (elitePoints == null ? division : LEGEND);
                double step = p.trackingGain() * (entering - previousForm) + p.driftGain() * boost * (z - expectedForm);
                double gained = bet.won() ? Math.max(0, step) : step;
                double barBefore = bar;
                boolean guarded = shield > 0;
                shield = Math.max(0, shield - 1);
                if (elitePoints != null) {
                    elitePoints += gained;
                    if (elitePoints < 0 && guarded) {
                        elitePoints = 0.0;
                    } else if (elitePoints < 0) {
                        elitePoints = null;
                        bar = p.demotionBar();
                        shield = 0;
                        if (division == LEGEND) {
                            changes.add(new Change(division, division - 1, RankDirection.DOWN, barBefore,
                                    p.demotionBar(), bet.id(), bet.settledAt()));
                            division--;
                            changedAt = bet.settledAt();
                        }
                    }
                } else {
                    bar += gained;
                    if (bar >= 100) {
                        if (division < LEGEND - 1) {
                            changes.add(new Change(division, division + 1, RankDirection.UP, barBefore, 0.0,
                                    bet.id(), bet.settledAt()));
                            division++;
                            bar = 0;
                            changedAt = bet.settledAt();
                        } else {
                            bar = 100;
                            elitePoints = 0.0;
                        }
                        shield = p.promotionShieldBets();
                    } else if (bar < 0) {
                        if (guarded || division == 0) {
                            bar = 0;
                        } else {
                            changes.add(new Change(division, division - 1, RankDirection.DOWN, barBefore,
                                    p.demotionBar(), bet.id(), bet.settledAt()));
                            division--;
                            bar = p.demotionBar();
                            shield = 0;
                            changedAt = bet.settledAt();
                        }
                    }
                }
            }
            previousForm = z;
            lastBetId = bet.id();
            accuracy = acc;
            form = z;
            if (division != null) {
                peak = peak == null ? division : Math.max(peak, division);
            }
            days.put(bet.settledAt().atZoneSameInstant(zone).toLocalDate(),
                    new Day(bet.settledAt().atZoneSameInstant(zone).toLocalDate(), count, division, bar, acc));
        }
        Bet last = bets.isEmpty() ? null : bets.getLast();
        return new Result(count, division, bar, elitePoints, shield, sincePlacement, accuracy, form, peak, changedAt,
                last == null ? null : last.id(), last == null ? null : last.settledAt(),
                List.copyOf(changes), List.copyOf(days.values()));
    }

    private static int clamp(int value, int low, int high) {
        return Math.max(low, Math.min(high, value));
    }

    record EliteCut(boolean elite, OffsetDateTime at) {
    }

    record Bet(UUID id, BetType type, int points, int max, boolean won, OffsetDateTime settledAt) {
    }

    record Change(Integer from, int to, RankDirection direction, Double barBefore, double barAfter, UUID betId,
                  OffsetDateTime at) {
    }

    record Day(LocalDate day, int settledCount, Integer division, double bar, Double accuracy) {
    }

    record Result(int settledCount, Integer division, double bar, Double elitePoints, int shieldLeft, int betsSincePlacement,
                  Double accuracy, Double form, Integer peak, OffsetDateTime changedAt, UUID lastBetId,
                  OffsetDateTime lastSettledAt, List<Change> changes, List<Day> days) {

        RankTier tier() {
            return tierOf(division);
        }
    }
}
