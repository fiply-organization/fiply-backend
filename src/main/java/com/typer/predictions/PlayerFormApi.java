package com.typer.predictions;

import java.util.List;
import java.util.UUID;

public interface PlayerFormApi {

    List<Integer> recentSettledPoints(UUID userId, int limit);
}
