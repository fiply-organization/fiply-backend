package com.typer.football;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public enum FixtureStatus {
    UPCOMING(Set.of("NS", "TBD")),
    LIVE(Set.of("1H", "HT", "2H", "ET", "BT", "P", "LIVE", "SUSP", "INT")),
    FINISHED(Set.of("FT", "AET", "PEN", "AWD", "WO")),
    POSTPONED(Set.of("PST")),
    CANCELLED(Set.of("CANC", "ABD"));

    private static final Map<String, FixtureStatus> BY_SHORT_CODE = Arrays.stream(values())
            .flatMap(status -> status.shortCodes.stream().map(code -> Map.entry(code, status)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

    private final Set<String> shortCodes;

    FixtureStatus(Set<String> shortCodes) {
        this.shortCodes = shortCodes;
    }

    public static FixtureStatus fromShort(String shortCode) {
        FixtureStatus status = BY_SHORT_CODE.get(shortCode);
        if (status == null) {
            return UPCOMING;
        }
        return status;
    }

    public boolean isFinished() {
        return this == FINISHED;
    }

    public boolean isLive() {
        return this == LIVE;
    }
}
