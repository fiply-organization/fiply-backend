package com.typer.predictions.internal;

import com.typer.predictions.PlayerFormApi;
import com.typer.predictions.SettledBet;
import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.predictions.internal.domain.SettledBetRow;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class PlayerFormApiImpl implements PlayerFormApi {

    private final UserPredictionRepository repository;

    @Override
    @Transactional(readOnly = true)
    public List<SettledBet> recentSettledBets(UUID userId, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return repository.findRecentSettledBets(userId, Limit.of(limit)).stream()
                .map(row -> new SettledBet(row.points() == null ? 0 : row.points(),
                        row.result() == PredictionResult.WON))
                .toList();
    }
}
