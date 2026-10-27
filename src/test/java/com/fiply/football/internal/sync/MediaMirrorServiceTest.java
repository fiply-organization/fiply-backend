package com.fiply.football.internal.sync;

import com.fiply.football.internal.MediaUrls;
import com.fiply.football.internal.domain.MediaFile;
import com.fiply.football.internal.domain.MediaFileRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MediaMirrorServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
    private static final Instant NOW = Instant.parse("2026-10-27T05:20:00Z");

    @TempDir
    Path dir;

    private HttpServer server;
    private String base;
    private final AtomicInteger requests = new AtomicInteger();
    private final MediaFileRepository repository = mock(MediaFileRepository.class);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/football/teams/347.png", exchange -> respond(exchange, 200, "image/png", PNG));
        server.createContext("/flags/pl.svg", exchange -> respond(exchange, 200, "image/svg+xml",
                "<svg/>".getBytes(StandardCharsets.UTF_8)));
        server.createContext("/football/teams/404.png", exchange -> respond(exchange, 404, "text/plain", new byte[]{'x'}));
        server.createContext("/football/teams/html.png", exchange -> respond(exchange, 200, "text/html", new byte[]{'x'}));
        server.createContext("/football/teams/busy.png", exchange -> respond(exchange, 429, "text/plain", new byte[]{'x'}));
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String type, byte[] body)
            throws IOException {
        requests.incrementAndGet();
        exchange.getResponseHeaders().add("Content-Type", type);
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private MediaMirrorService service(boolean syncEnabled) {
        FootballSyncProperties sync = new FootballSyncProperties(syncEnabled, null, null, null, null, null);
        MediaMirrorProperties media = new MediaMirrorProperties(dir, "127.0.0.1", 100, 1024, Duration.ZERO);
        return new MediaMirrorService(sync, media, repository, mock(MediaUrls.class), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void storesEachImageUnderItsSourcePathAndRecordsIt() throws IOException {
        when(repository.findMissingSourceUrls(anyInt()))
                .thenReturn(List.of(base + "/football/teams/347.png", base + "/flags/pl.svg"));

        service(true).mirrorMissing();

        assertThat(Files.readAllBytes(dir.resolve("football/teams/347.png"))).isEqualTo(PNG);
        assertThat(Files.readString(dir.resolve("flags/pl.svg"))).isEqualTo("<svg/>");
        ArgumentCaptor<MediaFile> saved = ArgumentCaptor.forClass(MediaFile.class);
        verify(repository, times(2)).save(saved.capture());
        MediaFile crest = saved.getAllValues().getFirst();
        assertThat(crest.getSourceUrl()).isEqualTo(base + "/football/teams/347.png");
        assertThat(crest.getPath()).isEqualTo("football/teams/347.png");
        assertThat(crest.getContentType()).isEqualTo("image/png");
        assertThat(crest.getSizeBytes()).isEqualTo(PNG.length);
        assertThat(crest.getSha256()).hasSize(64);
        assertThat(crest.getFetchedAt().toInstant()).isEqualTo(NOW);
        assertThat(saved.getAllValues().get(1).getContentType()).isEqualTo("image/svg+xml");
        try (var files = Files.list(dir.resolve("football/teams"))) {
            assertThat(files.map(path -> path.getFileName().toString())).containsExactly("347.png");
        }
    }

    @Test
    void skipsFailuresAndForeignHostsAndKeepsGoing() {
        when(repository.findMissingSourceUrls(anyInt())).thenReturn(List.of(
                "https://elsewhere.example/football/teams/1.png",
                base + "/football/teams/404.png",
                base + "/football/teams/html.png",
                base + "/football/teams/347.png"));

        service(true).mirrorMissing();

        assertThat(requests.get()).isEqualTo(3);
        verify(repository, times(1)).save(any());
        assertThat(dir.resolve("football/teams/347.png")).exists();
        assertThat(dir.resolve("football/teams/html.png")).doesNotExist();
    }

    @Test
    void stopsWhenTheMediaHostRateLimits() {
        when(repository.findMissingSourceUrls(anyInt()))
                .thenReturn(List.of(base + "/football/teams/busy.png", base + "/football/teams/347.png"));

        service(true).mirrorMissing();

        assertThat(requests.get()).isEqualTo(1);
        verify(repository, never()).save(any());
    }

    @Test
    void doesNothingWhileTheFootballSyncIsOff() {
        service(false).mirrorMissing();

        verify(repository, never()).findMissingSourceUrls(anyInt());
        assertThat(requests.get()).isZero();
    }

    @Test
    void mapsOnlySafePathsOnTheSourceHost() {
        String host = "media.api-sports.io";

        assertThat(MediaMirrorService.localPath("https://media.api-sports.io/football/teams/347.png", host))
                .contains("football/teams/347.png");
        assertThat(MediaMirrorService.localPath("https://media.api-sports.io/flags/gb-eng.svg", host))
                .contains("flags/gb-eng.svg");
        assertThat(MediaMirrorService.localPath("https://evil.example/football/teams/347.png", host)).isEmpty();
        assertThat(MediaMirrorService.localPath("https://media.api-sports.io/football/../../etc/passwd", host)).isEmpty();
        assertThat(MediaMirrorService.localPath("https://media.api-sports.io/football/%2e%2e/x.png", host)).isEmpty();
        assertThat(MediaMirrorService.localPath("https://media.api-sports.io/football/teams/1.png?v=2", host)).isEmpty();
        assertThat(MediaMirrorService.localPath("ftp://media.api-sports.io/football/teams/1.png", host)).isEmpty();
        assertThat(MediaMirrorService.localPath("not a url", host)).isEmpty();
    }
}
