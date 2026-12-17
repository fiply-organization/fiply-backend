package com.fiply.audit.internal;

import com.fiply.audit.internal.port.UserDirectoryPort;
import com.fiply.shared.events.AdminActionEvent;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class AdminActionLog {

    private static final int MAX_PAGE = 200;
    private static final int MAX_DETAIL = 500;

    private final JdbcTemplate jdbcTemplate;
    private final UserDirectoryPort userDirectoryPort;

    @Transactional
    public void record(AdminActionEvent event) {
        String detail = event.detail() == null || event.detail().length() <= MAX_DETAIL
                ? event.detail()
                : event.detail().substring(0, MAX_DETAIL);
        jdbcTemplate.update("""
                        insert into admin_actions (id, admin_id, action, target_type, target_id, detail, acted_at)
                        values (?, ?, ?, ?, ?, ?, ?)
                        on conflict (id) do nothing
                        """,
                event.id(), event.adminId(), event.action(), event.targetType(), event.targetId(), detail,
                event.at());
    }

    @Transactional(readOnly = true)
    public Page search(String targetType, String targetId, UUID adminId, int offset, int limit) {
        return search(targetType, targetId, adminId, null, null, null, offset, limit);
    }

    @Transactional(readOnly = true)
    public Page search(String targetType, String targetId, UUID adminId, String action, OffsetDateTime since,
                       OffsetDateTime until, int offset, int limit) {
        StringBuilder where = new StringBuilder(" where true");
        List<Object> params = new ArrayList<>();
        if (targetType != null && !targetType.isBlank()) {
            where.append(" and target_type = ?");
            params.add(targetType.trim());
        }
        if (targetId != null && !targetId.isBlank()) {
            where.append(" and target_id = ?");
            params.add(targetId.trim());
        }
        if (adminId != null) {
            where.append(" and admin_id = ?");
            params.add(adminId);
        }
        if (action != null && !action.isBlank()) {
            where.append(" and action = ?");
            params.add(action.trim());
        }
        if (since != null) {
            where.append(" and acted_at >= ?");
            params.add(since);
        }
        if (until != null) {
            where.append(" and acted_at < ?");
            params.add(until);
        }
        long total = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "select count(*) from admin_actions" + where, Long.class, params.toArray()));
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(Math.max(offset, 0));
        pageParams.add(Math.clamp(limit, 1, MAX_PAGE));
        List<Raw> rows = jdbcTemplate.query(
                "select id, admin_id, action, target_type, target_id, detail, acted_at from admin_actions" + where
                        + " order by acted_at desc, id offset ? limit ?",
                (row, index) -> new Raw(row.getObject("id", UUID.class), row.getObject("admin_id", UUID.class),
                        row.getString("action"), row.getString("target_type"), row.getString("target_id"),
                        row.getString("detail"), row.getObject("acted_at", OffsetDateTime.class)),
                pageParams.toArray());
        Map<UUID, String> logins = userDirectoryPort.logins(rows.stream()
                .flatMap(row -> Stream.of(row.adminId(), userTarget(row)))
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        return new Page(total, rows.stream()
                .map(row -> new Entry(row.id(), row.adminId(), logins.get(row.adminId()), row.action(),
                        row.targetType(), row.targetId(), userTarget(row) == null ? null : logins.get(userTarget(row)),
                        row.detail(), row.actedAt()))
                .toList());
    }

    @Transactional(readOnly = true)
    public List<Entry> concerning(UUID userId) {
        return search("USER", userId.toString(), null, 0, MAX_PAGE).actions();
    }

    @Transactional
    public int forgetDetailsOf(UUID userId) {
        return jdbcTemplate.update(
                "update admin_actions set detail = null where target_type = 'USER' and target_id = ?",
                userId.toString());
    }

    private static UUID userTarget(Raw row) {
        if (!"USER".equals(row.targetType())) {
            return null;
        }
        try {
            return UUID.fromString(row.targetId());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private record Raw(UUID id, UUID adminId, String action, String targetType, String targetId, String detail,
                       OffsetDateTime actedAt) {
    }

    @Schema(name = "AdminActionPage", description = "One page of the back office's action log, newest first.")
    public record Page(@Schema(description = "Actions matching the filters, not only this page") long total,
                       List<Entry> actions) {
    }

    @Schema(name = "AdminAction", description = "One thing an admin did in the back office.")
    public record Entry(
            UUID id,
            UUID adminId,
            @Schema(description = "The admin's nickname, null when the account is gone") @Nullable String adminLogin,
            @Schema(description = "What was done, e.g. SUSPEND, RENAME, SET_LIMITS, OVERRIDE_RESULT",
                    example = "SUSPEND") String action,
            @Schema(description = "What it was done to: USER, GROUP, FIXTURE, REPORT or SETTING", example = "USER")
            String targetType,
            @Schema(description = "Id of that thing: an account or group id, a fixture apiId, a setting name")
            String targetId,
            @Schema(description = "The player's nickname when the target is an account, null otherwise")
            @Nullable String targetLogin,
            @Schema(description = "A short note on the action, e.g. a suspension's end or new limits; never a "
                    + "player's personal data") @Nullable String detail,
            OffsetDateTime actedAt
    ) {
    }
}
