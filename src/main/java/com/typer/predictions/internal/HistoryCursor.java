package com.typer.predictions.internal;

import com.typer.predictions.internal.port.FixturePort;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

record HistoryCursor(OffsetDateTime kickoffAt, Long fixtureApiId) {

    private static final String SEPARATOR = ":";
    private static final long LATEST_SENSIBLE_EPOCH_MILLI = 253_402_300_799_000L;
    private static final HistoryCursor FIRST_PAGE = new HistoryCursor(null, null);

    static HistoryCursor parse(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return FIRST_PAGE;
        }
        String[] parts = cursor.trim().split(SEPARATOR);
        if (parts.length != 2) {
            throw new InvalidCursorException(cursor);
        }
        try {
            long epochMilli = Long.parseLong(parts[0]);
            if (epochMilli < 0 || epochMilli > LATEST_SENSIBLE_EPOCH_MILLI) {
                throw new InvalidCursorException(cursor);
            }
            OffsetDateTime kickoffAt = Instant.ofEpochMilli(epochMilli).atOffset(ZoneOffset.UTC);
            return new HistoryCursor(kickoffAt, Long.parseLong(parts[1]));
        } catch (NumberFormatException ignored) {
            throw new InvalidCursorException(cursor);
        }
    }

    static String of(FixturePort.FixtureListItem last) {
        return last.kickoffAt().toInstant().toEpochMilli() + SEPARATOR + last.apiId();
    }
}
