package com.fiply.achievements.internal.adapter;

import com.fiply.achievements.internal.PlayerRecord;
import com.fiply.achievements.internal.port.PlayerRecordPort;
import com.fiply.predictions.PlayerFormApi;
import com.fiply.predictions.PlayerRecordApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PredictionsRecordAdapter implements PlayerRecordPort {

    private final PlayerRecordApi playerRecordApi;
    private final PlayerFormApi playerFormApi;

    @Override
    public PlayerRecord of(UUID userId) {
        PlayerRecordApi.PlayerRecord record = playerRecordApi.recordOf(userId);
        return new PlayerRecord(record.scorers(), record.exactScores(), record.assists(), record.cards(),
                record.matches());
    }

    @Override
    public long matchesWithPoints(UUID userId, OffsetDateTime from, OffsetDateTime until) {
        return playerRecordApi.matchesWithPoints(userId, from, until);
    }

    @Override
    public long scorersHit(UUID userId, OffsetDateTime from, OffsetDateTime until) {
        return playerRecordApi.scorersHit(userId, from, until);
    }

    @Override
    public boolean isActive(UUID userId) {
        return playerFormApi.isActive(userId);
    }
}
