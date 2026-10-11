package com.fiply.football;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public enum FixtureStatus {
    UPCOMING(Set.of("NS", "TBD")),
    LIVE(Set.of("1H", "HT", "2H", "ET", "BT", "P", "LIVE", "SUSP", "INT")),
    FINISHED(Set.of("FT", "AET", "PEN", "AWD", "WO")),
    POSTPONED(Set.of("PST")),
    ABANDONED(Set.of("ABD")),
    CANCELLED(Set.of("CANC"));

    private static final Map<String, FixtureStatus> BY_SHORT_CODE = Arrays.stream(values())
            .flatMap(status -> status.shortCodes.stream().map(code -> Map.entry(code, status)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

    private final Set<String> shortCodes;

    FixtureStatus(Set<String> shortCodes) {
        this.shortCodes = shortCodes;
    }

    public static Optional<FixtureStatus> parse(String shortCode) {
        return Optional.ofNullable(BY_SHORT_CODE.get(shortCode));
    }

    public static FixtureStatus fromShort(String shortCode) {
        return parse(shortCode).orElse(UPCOMING);
    }

    public boolean isSettled() {
        return this == FINISHED || this == CANCELLED;
    }

    public boolean isFinished() {
        return this == FINISHED;
    }

    public boolean isLive() {
        return this == LIVE;
    }
}
