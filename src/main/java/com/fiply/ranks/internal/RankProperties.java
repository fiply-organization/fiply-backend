package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import com.fiply.shared.game.BetType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "app.rank")
public record RankProperties(
        int windowSize,
        int minPredictions,
        Map<BetType, Integer> baselineBp,
        double targetMin,
        double targetStep,
        double trackingGain,
        double driftGain,
        double driftBoost,
        int driftBoostBets,
        double placementShrink,
        RankTier placementMaxTier,
        double placementBar,
        double demotionBar,
        int promotionShieldBets,
        double legendBarCap,
        int carryOverDivisions,
        Season season
) {

    public RankProperties {
        for (BetType type : BetType.values()) {
            if (baselineBp == null || baselineBp.get(type) == null) {
                throw new IllegalStateException("app.rank.baseline-bp has no norm for " + type);
            }
        }
    }

    public long baseline(BetType type) {
        return switch (type) {
            case EXACT_SCORE, SCORER, ASSIST, CARDS -> baselineBp.get(type);
        };
    }

    public record Season(String zone, List<Long> extendingLeagueIds, Duration freezeGrace, String freezeCron) {
    }
}
