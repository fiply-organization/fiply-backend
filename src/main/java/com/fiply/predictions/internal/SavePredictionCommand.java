package com.fiply.predictions.internal;

import com.fiply.shared.game.CardsBucket;

public record SavePredictionCommand(
        Integer homeGoals,
        Integer awayGoals,
        PlayerPick scorer,
        PlayerPick assist,
        CardsBucket cardsBucket
) {

    boolean hasExactScore() {
        return homeGoals != null && awayGoals != null;
    }

    public record PlayerPick(Long playerApiId) {

        public static final PlayerPick NOBODY = new PlayerPick(null);

        public static PlayerPick of(Long playerApiId, boolean nobody) {
            if (nobody) {
                return NOBODY;
            }
            return playerApiId == null ? null : new PlayerPick(playerApiId);
        }

        boolean isNobody() {
            return playerApiId == null;
        }
    }
}
