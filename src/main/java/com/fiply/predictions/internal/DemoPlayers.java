package com.fiply.predictions.internal;

import com.fiply.predictions.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class DemoPlayers {

    private static final UUID NOBODY = new UUID(0, 0);

    private final UserDirectoryPort userDirectoryPort;

    Collection<UUID> leftOutOfCounts() {
        Set<UUID> demo = userDirectoryPort.demoPlayerIds();
        return demo.isEmpty() ? List.of(NOBODY) : demo;
    }
}
