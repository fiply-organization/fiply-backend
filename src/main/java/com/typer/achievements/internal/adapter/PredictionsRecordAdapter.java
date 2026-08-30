package com.typer.achievements.internal.adapter;

import com.typer.achievements.internal.PlayerRecord;
import com.typer.achievements.internal.port.PlayerRecordPort;
import com.typer.predictions.PlayerRecordApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class PredictionsRecordAdapter implements PlayerRecordPort {

    private final PlayerRecordApi playerRecordApi;

    @Override
    public PlayerRecord of(UUID userId) {
        PlayerRecordApi.PlayerRecord record = playerRecordApi.recordOf(userId);
        return new PlayerRecord(record.settledBets(), record.exactScores(),
                record.seasonMarketHits(), record.points());
    }
}
