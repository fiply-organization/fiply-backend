package com.typer.ranks.internal.adapter;

import com.typer.predictions.PlayerFormApi;
import com.typer.ranks.internal.port.PlayerFormPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PredictionsFormAdapter implements PlayerFormPort {

    private final PlayerFormApi playerFormApi;

    @Override
    public List<Integer> recentSettledPoints(UUID userId, int limit) {
        return playerFormApi.recentSettledPoints(userId, limit);
    }
}
