package com.fiply.moderation.internal;

import com.fiply.moderation.internal.port.CurrentUserPort;
import com.fiply.moderation.internal.port.UserDirectoryPort;
import com.fiply.shared.events.AdminActionEvent;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WarningService {

    private static final String COLUMNS = "id, report_id, message, warned_at, acknowledged_at";
    private static final RowMapper<WarningView> VIEW = (row, index) -> new WarningView(
            row.getObject("id", UUID.class), row.getObject("report_id", UUID.class), row.getString("message"),
            row.getObject("warned_at", OffsetDateTime.class), row.getObject("acknowledged_at", OffsetDateTime.class));

    private final JdbcTemplate jdbcTemplate;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectory;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public WarningView warn(UUID userId, String message, UUID reportId) {
        if (!userDirectory.isActive(userId)) {
            throw new UnknownPlayerException(userId);
        }
        UUID adminId = currentUserPort.currentUserId();
        UUID id = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbcTemplate.update("""
                        insert into player_warnings (id, user_id, admin_id, report_id, message, warned_at)
                        values (?, ?, ?, ?, ?, ?)
                        """,
                id, userId, adminId, reportId, message.trim(), now);
        eventPublisher.publishEvent(AdminActionEvent.of(adminId, "WARN", "USER", userId,
                reportId == null ? null : "report " + reportId, now));
        return new WarningView(id, reportId, message.trim(), now, null);
    }

    @Transactional(readOnly = true)
    public List<WarningView> warningsOf(UUID userId) {
        return jdbcTemplate.query("select " + COLUMNS + " from player_warnings where user_id = ? "
                + "order by warned_at desc, id", VIEW, userId);
    }

    @Transactional(readOnly = true)
    public List<WarningView> myWarnings() {
        return warningsOf(currentUserPort.currentUserId());
    }

    @Transactional
    public void acknowledge(UUID warningId) {
        int updated = jdbcTemplate.update("""
                        update player_warnings set acknowledged_at = coalesce(acknowledged_at, ?)
                        where id = ? and user_id = ?
                        """,
                OffsetDateTime.now(clock), warningId, currentUserPort.currentUserId());
        if (updated == 0) {
            throw new WarningNotFoundException(warningId);
        }
    }

    @Transactional
    public int forget(UUID userId) {
        jdbcTemplate.update("update player_warnings set admin_id = null where admin_id = ?", userId);
        return jdbcTemplate.update("delete from player_warnings where user_id = ?", userId);
    }

    @Schema(description = "A warning an admin gave a player for breaking the rules.")
    public record WarningView(
            UUID id,
            @Schema(description = "The report it answers, null when given without one") @Nullable UUID reportId,
            @Schema(description = "What the player is told, as the admin wrote it") String message,
            OffsetDateTime warnedAt,
            @Schema(description = "When the player confirmed reading it, null until then") @Nullable
            OffsetDateTime acknowledgedAt
    ) {
    }
}
