package com.fiply.users.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fiply.shared.StatsGrain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Accounts over a chosen range of days, counted per day or per hour in the site's display "
        + "zone, plus how today's accounts split by sign-in method, language and last visit.")
public record AdminUserSeries(
        @Schema(description = "First day of the range") LocalDate from,
        @Schema(description = "Last day of the range, today at the latest") LocalDate to,
        @Schema(description = "How the range is split; HOUR falls back to DAY past seven days") StatsGrain grain,
        @Schema(description = "Accounts created before the range, deleted ones too: the start of the running total")
        long accountsBefore,
        @Schema(description = "Accounts created before the range that still exist: the start of the running total "
                + "of today's accounts") long activeBefore,
        @Schema(description = "One entry per day or per hour of the range, oldest first, quiet ones included; "
                + "with HOUR it stops at the current hour")
        List<Day> days,
        @Schema(description = "Accounts that are not deleted, per way of signing in; an account with two counts twice")
        List<Segment> providers,
        @Schema(description = "Accounts that are not deleted, per app language") List<Segment> languages,
        @Schema(description = "Accounts that are not deleted, per client of their last visit; NONE when unknown")
        List<Segment> lastSeenClients,
        @Schema(description = "Accounts that are not deleted, by how long ago they last opened the app")
        LastSeen lastSeen
) {

    @Schema(name = "AdminUserSeriesDay", description = "Sign-ups in one day or hour, in total and per client they "
            + "came from.")
    public record Day(LocalDate day,
                      @Schema(description = "Start of the day or hour in the display zone") LocalDateTime start,
                      long signUps, long android, long ios, long web,
                      @Schema(description = "Sign-ups from another or an unknown client") long other,
                      @Schema(description = "Of the sign-ups, accounts deleted since") long deleted) {
    }

    record Before(long accounts, long active) {
    }

    @Schema(name = "AdminUserSegment")
    public record Segment(String key, long accounts) {
    }

    @Schema(name = "AdminUserLastSeen", description = "Disjoint buckets of the last visit, newest first.")
    public record LastSeen(
            @Schema(description = "Within the last 24 hours") long day,
            @Schema(description = "Between one and seven days ago") long week,
            @Schema(description = "Between seven and thirty days ago") long month,
            @Schema(description = "Between thirty and ninety days ago") long quarter,
            @Schema(description = "More than ninety days ago") long older,
            @Schema(description = "No visit recorded") long never
    ) {
    }
}
