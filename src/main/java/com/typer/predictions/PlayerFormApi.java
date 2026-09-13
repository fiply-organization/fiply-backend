package com.typer.predictions;

import java.util.List;
import java.util.UUID;

public interface PlayerFormApi {

    List<SettledBet> recentSettledBets(UUID userId, int limit);
}
