package com.fiply.achievements.internal.port;

import com.fiply.achievements.internal.PlayerRecord;

import java.util.UUID;

public interface PlayerRecordPort {

    PlayerRecord of(UUID userId);

    boolean isActive(UUID userId);
}
