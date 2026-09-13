package com.typer.ranks.internal.port;

import java.util.List;
import java.util.UUID;

public interface PlayerFormPort {

    List<SettledBet> recentSettledBets(UUID userId, int limit);

    record SettledBet(int points, boolean won) {
    }
}
