package com.fiply.football.internal.sync;

import com.fiply.football.internal.MediaUrls;
import com.fiply.football.internal.domain.MediaFile;
import com.fiply.football.internal.domain.MediaFileRepository;
import com.fiply.shared.LogMasking;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Component
@Slf4j
public class MediaMirrorService {

    private static final Pattern SAFE_PATH = Pattern.compile("(/[A-Za-z0-9_-][A-Za-z0-9._-]*)+");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    private final FootballSyncProperties syncProperties;
    private final MediaMirrorProperties properties;
    private final MediaFileRepository repository;
    private final MediaUrls mediaUrls;
    private final Clock clock;
    private final RestClient client;

    public MediaMirrorService(FootballSyncProperties syncProperties,
                              MediaMirrorProperties properties,
                              MediaFileRepository repository,
                              MediaUrls mediaUrls,
                              Clock clock) {
        this.syncProperties = syncProperties;
        this.properties = properties;
        this.repository = repository;
        this.mediaUrls = mediaUrls;
        this.clock = clock;
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.client = RestClient.builder()
                .requestFactory(requestFactory)
                .requestInterceptor(new MediaRequestPacer(properties.minRequestInterval()))
                .build();
    }

    @Scheduled(cron = "${football.media.cron:0 20 5 * * *}")
    @SchedulerLock(name = "football.media-mirror", lockAtMostFor = "PT1H")
    public void scheduledMirror() {
        mirrorMissing();
    }

    public void mirrorMissing() {
        if (!syncProperties.isEnabled()) {
            return;
        }
        List<String> urls = repository.findMissingSourceUrls(properties.batch());
        int stored = 0;
        int skipped = 0;
        int failed = 0;
        for (String url : urls) {
            Optional<String> path = localPath(url, properties.sourceHost());
            if (path.isEmpty()) {
                skipped++;
                continue;
            }
            try {
                store(url, path.get());
                stored++;
            } catch (HttpClientErrorException.TooManyRequests e) {
                log.warn("Media mirror stopped at {}: the media host is rate limiting", url);
                break;
            } catch (DataIntegrityViolationException e) {
                log.info("Media {} was stored by a concurrent run", url);
            } catch (RestClientException | IOException e) {
                failed++;
                log.warn("Media {} not mirrored: {}", url, LogMasking.describe(e));
            }
        }
        log.info("Media mirror: {} stored, {} skipped, {} failed of {} missing", stored, skipped, failed, urls.size());
        if (stored > 0) {
            mediaUrls.reload();
        }
    }

    static Optional<String> localPath(String url, String sourceHost) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        boolean web = "https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme());
        if (!web || !sourceHost.equalsIgnoreCase(uri.getHost()) || uri.getRawQuery() != null
                || uri.getRawPath() == null || !SAFE_PATH.matcher(uri.getRawPath()).matches()) {
            return Optional.empty();
        }
        return Optional.of(uri.getRawPath().substring(1));
    }

    private void store(String url, String path) throws IOException {
        ResponseEntity<byte[]> response = client.get().uri(URI.create(url)).retrieve().toEntity(byte[].class);
        byte[] body = response.getBody();
        MediaType type = response.getHeaders().getContentType();
        if (body == null || body.length == 0) {
            throw new IOException("empty body");
        }
        if (body.length > properties.maxBytes()) {
            throw new IOException("body of " + body.length + " bytes is over the limit");
        }
        if (type == null || !"image".equals(type.getType())) {
            throw new IOException("not an image: " + type);
        }
        Path root = properties.dir().toAbsolutePath().normalize();
        Path target = root.resolve(path).normalize();
        if (!target.startsWith(root)) {
            throw new IOException("path outside the media directory");
        }
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), ".mirror-", ".part");
        try {
            Files.write(temp, body);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
        repository.save(MediaFile.of(url, path, type.getType() + "/" + type.getSubtype(), body.length, sha256(body),
                OffsetDateTime.now(clock)));
    }

    private static String sha256(byte[] body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing from the JDK", e);
        }
    }
}
