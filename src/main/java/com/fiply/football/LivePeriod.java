package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;
import java.util.Optional;

@Schema(description = "Which part of a match in play we are in, read from the provider's status. HALF_TIME and "
        + "BREAK (before extra time) are pauses; INTERRUPTED is a match halted on the pitch.")
public enum LivePeriod {

    FIRST_HALF, HALF_TIME, SECOND_HALF, BREAK, EXTRA_TIME, PENALTIES, INTERRUPTED;

    private static final Map<String, LivePeriod> BY_PROVIDER_STATUS = Map.of(
            "1H", FIRST_HALF,
            "HT", HALF_TIME,
            "2H", SECOND_HALF,
            "BT", BREAK,
            "ET", EXTRA_TIME,
            "P", PENALTIES,
            "INT", INTERRUPTED,
            "SUSP", INTERRUPTED);

    public static Optional<LivePeriod> fromProviderStatus(String status) {
        return Optional.ofNullable(status == null ? null : BY_PROVIDER_STATUS.get(status));
    }
}
