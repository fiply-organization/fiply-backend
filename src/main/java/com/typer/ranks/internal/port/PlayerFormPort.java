package com.typer.ranks.internal.port;

import java.util.List;
import java.util.UUID;

public interface PlayerFormPort {

    List<Integer> recentSettledPoints(UUID userId, int limit);
}
