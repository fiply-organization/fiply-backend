package com.fiply.ranks.internal;

import java.util.UUID;

public class RankNotVisibleException extends RuntimeException {

    public RankNotVisibleException(UUID userId) {
        super("No player " + userId + " among the people you share a group with");
    }
}
