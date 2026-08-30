package com.typer.achievements.internal.port;

import com.typer.achievements.internal.PlayerRecord;

import java.util.UUID;

public interface PlayerRecordPort {

    PlayerRecord of(UUID userId);
}
