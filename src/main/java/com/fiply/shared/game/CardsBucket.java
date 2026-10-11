package com.fiply.shared.game;

public enum CardsBucket {
    NONE,
    ONE_TO_FOUR,
    FIVE_OR_MORE;

    public static CardsBucket fromTotalCards(int totalCards) {
        if (totalCards <= 0) {
            return NONE;
        }
        if (totalCards < 5) {
            return ONE_TO_FOUR;
        }
        return FIVE_OR_MORE;
    }
}
