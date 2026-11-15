package com.fiply.config;

import com.fiply.config.mail.MailQueue;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.OffsetDateTime;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminHealthController {

    private final JdbcTemplate jdbcTemplate;
    private final MailQueue mailQueue;

    @Operation(summary = "Is anything stuck",
            description = "Events whose listener has not finished, and mail sent or lost since this instance "
                    + "started. A growing count of waiting events, or failed mail with none sent after it, needs a "
                    + "look in the logs.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/health")
    HealthView health() {
        EventsView events = jdbcTemplate.queryForObject("""
                        select count(*) as waiting,
                               count(*) filter (where status = 'FAILED') as failed,
                               min(publication_date) as oldest
                        from event_publication
                        where completion_date is null
                        """,
                (row, rowNum) -> new EventsView(row.getLong("waiting"), row.getLong("failed"),
                        row.getObject("oldest", OffsetDateTime.class)));
        MailQueue.Stats mail = mailQueue.stats();
        return new HealthView(events, new MailView(mail.sent(), mail.failed(), mail.lastSentAt(), mail.lastFailedAt(),
                mail.waiting(), mail.countingSince()));
    }

    @Schema(name = "AdminHealth", description = "What may be stuck right now.")
    record HealthView(EventsView events, MailView mail) {
    }

    @Schema(name = "AdminHealthEvents", description = "Module events not yet handled by every listener.")
    record EventsView(
            @Schema(description = "Not finished yet, failed ones included; a few for a moment is normal")
            long waiting,
            @Schema(description = "Failed and waiting for the resubmission job") long failed,
            @Schema(description = "When the oldest of them was published; null when none waits")
            @Nullable OffsetDateTime oldestWaitingSince
    ) {
    }

    @Schema(name = "AdminHealthMail", description = "Mail of this instance since it started; a deploy resets it.")
    record MailView(
            long sent,
            @Schema(description = "Given up on after every retry") long failed,
            @Nullable Instant lastSentAt,
            @Nullable Instant lastFailedAt,
            @Schema(description = "Queued and not sent yet") int waiting,
            @Schema(description = "When this instance started counting") Instant countingSince
    ) {
    }
}
