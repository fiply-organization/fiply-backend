package com.typer.shared.game;

public enum CardsBucket {
    NONE,
    UNDER_3,
    OVER_3;

    public static CardsBucket fromTotalCards(int totalCards) {
        if (totalCards <= 0) {
            return NONE;
        }
        if (totalCards < 3) {
            return UNDER_3;
        }
        return OVER_3;
    }
}
