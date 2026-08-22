package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Component
public class RankLadder {

    private final RankProperties properties;
    private final List<RankTier> rankedTiers;
    private final List<Integer> floors;

    public RankLadder(RankProperties properties) {
        this.properties = properties;
        this.rankedTiers = Arrays.stream(RankTier.values()).filter(RankTier::isRanked).toList();
        this.floors = buildFloors(rankedTiers.size(), properties.topRating(), properties.curve());
    }

    private static List<Integer> buildFloors(int tiers, int topRating, double curve) {
        List<Integer> steps = new ArrayList<>(tiers);
        int last = tiers - 1;
        int previous = -1;
        for (int index = 0; index < tiers; index++) {
            int floor = (int) Math.round(topRating * Math.pow((double) index / last, curve));
            steps.add(Math.max(floor, previous + 1));
            previous = steps.getLast();
        }
        return List.copyOf(steps);
    }

    public Standing standingFor(int settledPredictions, int rating) {
        if (settledPredictions < properties.minPredictions()) {
            return new Standing(RankTier.UNRANKED, rating, settledPredictions, properties.minPredictions());
        }
        int index = indexOf(rating);
        RankTier tier = rankedTiers.get(index);
        int floor = floors.get(index);
        int span = tier == RankTier.MASTER ? rating - floor : floors.get(index + 1) - floor;
        return new Standing(tier, rating, rating - floor, span);
    }

    private int indexOf(int rating) {
        for (int candidate = floors.size() - 1; candidate >= 0; candidate--) {
            if (rating >= floors.get(candidate)) {
                return candidate;
            }
        }
        return 0;
    }

    public int windowSize() {
        return properties.windowSize();
    }

    List<Integer> floors() {
        return floors;
    }

    public record Standing(RankTier tier, int rating, int progress, int target) {
    }
}
