package com.fiply.football.internal;

import com.fiply.football.internal.domain.MediaFile;
import com.fiply.football.internal.domain.MediaFileRepository;
import com.fiply.football.internal.sync.MediaMirrorProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Component
public class MediaUrls {

    static final Duration REFRESH_AFTER = Duration.ofMinutes(10);

    private final MediaFileRepository repository;
    private final Path dir;
    private final String publicBase;
    private final Clock clock;
    private volatile Map<String, String> served = Map.of();
    private volatile Instant loadedAt = Instant.EPOCH;

    public MediaUrls(MediaFileRepository repository,
                     MediaMirrorProperties properties,
                     @Value("${football.media.public-url:}") String publicUrl,
                     Clock clock) {
        this.repository = repository;
        this.dir = properties.dir().toAbsolutePath().normalize();
        this.publicBase = publicUrl == null ? "" : publicUrl.replaceAll("/+$", "");
        this.clock = clock;
    }

    public String resolve(String sourceUrl) {
        if (sourceUrl == null || publicBase.isEmpty()) {
            return sourceUrl;
        }
        String path = current().get(sourceUrl);
        return path == null ? sourceUrl : publicBase + "/" + path;
    }

    public void reload() {
        Map<String, String> files = new HashMap<>();
        for (MediaFile file : repository.findAll()) {
            if (Files.isRegularFile(dir.resolve(file.getPath()))) {
                files.put(file.getSourceUrl(), file.getPath());
            }
        }
        served = Map.copyOf(files);
        loadedAt = clock.instant();
    }

    private Map<String, String> current() {
        if (loadedAt.plus(REFRESH_AFTER).isBefore(clock.instant())) {
            synchronized (this) {
                if (loadedAt.plus(REFRESH_AFTER).isBefore(clock.instant())) {
                    reload();
                }
            }
        }
        return served;
    }
}
