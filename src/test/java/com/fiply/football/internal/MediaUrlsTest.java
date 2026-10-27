package com.fiply.football.internal;

import com.fiply.football.internal.domain.MediaFile;
import com.fiply.football.internal.domain.MediaFileRepository;
import com.fiply.football.internal.sync.MediaMirrorProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MediaUrlsTest {

    private static final String CREST = "https://media.api-sports.io/football/teams/347.png";
    private static final String LOST_CREST = "https://media.api-sports.io/football/teams/348.png";
    private static final String NEW_CREST = "https://media.api-sports.io/football/teams/999.png";
    private static final String PUBLIC = "https://api.fiply.app/media";
    private static final Instant NOW = Instant.parse("2026-10-27T10:00:00Z");

    @TempDir
    Path dir;

    private final MediaFileRepository repository = mock(MediaFileRepository.class);

    static MediaUrls passThrough() {
        return new MediaUrls(mock(MediaFileRepository.class), properties(Path.of("unused")), "",
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static MediaMirrorProperties properties(Path dir) {
        return new MediaMirrorProperties(dir, null, null, null, null);
    }

    private MediaUrls mediaUrls(String publicUrl, Clock clock) throws IOException {
        Files.createDirectories(dir.resolve("football/teams"));
        Files.write(dir.resolve("football/teams/347.png"), new byte[]{1});
        when(repository.findAll()).thenReturn(List.of(
                MediaFile.of(CREST, "football/teams/347.png", "image/png", 1, "0".repeat(64), OffsetDateTime.now()),
                MediaFile.of(LOST_CREST, "football/teams/348.png", "image/png", 1, "0".repeat(64),
                        OffsetDateTime.now())));
        return new MediaUrls(repository, properties(dir), publicUrl, clock);
    }

    @Test
    void servesOurCopyWhenItIsOnDiskAndTheProvidersOtherwise() throws IOException {
        MediaUrls urls = mediaUrls(PUBLIC + "/", Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(urls.resolve(CREST)).isEqualTo(PUBLIC + "/football/teams/347.png");
        assertThat(urls.resolve(LOST_CREST)).as("recorded, but its file is gone").isEqualTo(LOST_CREST);
        assertThat(urls.resolve(NEW_CREST)).as("not collected yet").isEqualTo(NEW_CREST);
        assertThat(urls.resolve(null)).isNull();
    }

    @Test
    void withoutAPublicUrlEveryAddressStaysTheProviders() throws IOException {
        MediaUrls urls = mediaUrls("", Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(urls.resolve(CREST)).isEqualTo(CREST);
    }

    @Test
    void readsTheStoredFilesAgainOnlyAfterTheRefreshInterval() throws IOException {
        MutableClock clock = new MutableClock(NOW);
        MediaUrls urls = mediaUrls(PUBLIC, clock);

        urls.resolve(CREST);
        urls.resolve(CREST);
        clock.now = NOW.plus(MediaUrls.REFRESH_AFTER).plusSeconds(1);
        urls.resolve(CREST);
        clock.now = clock.now.plus(MediaUrls.REFRESH_AFTER).plusSeconds(1);
        urls.resolve(CREST);

        verify(repository, times(3)).findAll();
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
