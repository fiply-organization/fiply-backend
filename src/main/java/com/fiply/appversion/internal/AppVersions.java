package com.fiply.appversion.internal;

import com.fiply.shared.events.AdminActionEvent;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AppVersions {

    private static final String SELECT =
            "select platform, latest_version, min_supported_version, whats_new, changed_at from app_versions";
    private static final RowMapper<AppVersion> ROW = (row, index) -> new AppVersion(
            AppPlatform.valueOf(row.getString("platform")),
            row.getString("latest_version"),
            row.getString("min_supported_version"),
            List.of((String[]) row.getArray("whats_new").getArray()),
            row.getObject("changed_at", OffsetDateTime.class));

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;

    public record AppVersion(AppPlatform platform, String latestVersion, @Nullable String minSupportedVersion,
                             List<String> whatsNew, OffsetDateTime changedAt) {
    }

    @Transactional(readOnly = true)
    public AppVersion of(AppPlatform platform) {
        return jdbcTemplate.queryForObject(SELECT + " where platform = ?", ROW, platform.name());
    }

    @Transactional(readOnly = true)
    public List<AppVersion> all() {
        return jdbcTemplate.query(SELECT + " order by platform desc", ROW);
    }

    @Transactional
    public AppVersion set(UUID adminId, AppPlatform platform, String latestVersion,
                          @Nullable String minSupportedVersion, List<String> whatsNew) {
        if (minSupportedVersion != null
                && Arrays.compare(numbers(minSupportedVersion), numbers(latestVersion)) > 0) {
            throw new InvalidAppVersionException("minSupportedVersion cannot be higher than latestVersion");
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbcTemplate.update("""
                        update app_versions
                        set latest_version = ?, min_supported_version = ?, whats_new = ?, changed_at = ?
                        where platform = ?
                        """,
                latestVersion, minSupportedVersion, whatsNew.toArray(String[]::new), now, platform.name());
        eventPublisher.publishEvent(AdminActionEvent.of(adminId, "SET_APP_VERSION", "SETTING",
                "app-version-" + platform, "latest " + latestVersion + ", min supported " + minSupportedVersion, now));
        return of(platform);
    }

    private static int[] numbers(String version) {
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }
}
