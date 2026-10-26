package com.fiply.football.internal.sync;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;

@ConfigurationProperties(prefix = "football.media")
public record MediaMirrorProperties(
        Path dir,
        String sourceHost,
        Integer batch,
        Integer maxBytes,
        Duration minRequestInterval
) {

    public MediaMirrorProperties {
        if (dir == null) {
            dir = Path.of("/data/media");
        }
        if (sourceHost == null || sourceHost.isBlank()) {
            sourceHost = "media.api-sports.io";
        }
        if (batch == null || batch < 1) {
            batch = 3000;
        }
        if (maxBytes == null || maxBytes < 1) {
            maxBytes = 2 * 1024 * 1024;
        }
        if (minRequestInterval == null || minRequestInterval.isNegative()) {
            minRequestInterval = Duration.ofMillis(200);
        }
    }
}
