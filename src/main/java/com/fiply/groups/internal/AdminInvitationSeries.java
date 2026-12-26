package com.fiply.groups.internal;

import com.fiply.shared.StatsGrain;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "How players get into groups over a chosen range of days, counted in the site's display zone.")
public record AdminInvitationSeries(
        @Schema(description = "First day of the range") LocalDate from,
        @Schema(description = "Last day of the range, today at the latest") LocalDate to,
        @Schema(description = "How the range is split; HOUR falls back to DAY past seven days") StatsGrain grain,
        @Schema(description = "The first event ever recorded: days before it are unknown, not zero. Null until "
                + "something happens") @Nullable OffsetDateTime countedFrom,
        @Schema(description = "Invitations waiting for an answer now, whenever they were sent") long waiting,
        @Schema(description = "One entry per day or per hour of the range, oldest first, quiet ones included; "
                + "with HOUR it stops at the current hour") List<Day> days
) {

    @Schema(name = "AdminInvitationSeriesDay", description = "What happened that day or hour; an invitation "
            + "accepted today may have been sent earlier.")
    public record Day(
            LocalDate day,
            @Schema(description = "Start of the day or hour in the display zone") LocalDateTime start,
            @Schema(description = "Invitations players sent to other players") long sent,
            @Schema(description = "Invited players who joined, from the invitation or with the group's code")
            long accepted,
            @Schema(description = "Invitations turned down") long declined,
            @Schema(description = "Invitations taken back, or dropped when the sender left the group, one player "
                    + "blocked the other or an admin added the player") long withdrawn,
            @Schema(description = "Players who joined with the group's code or link and had no invitation")
            long joinedByCode
    ) {
    }
}
