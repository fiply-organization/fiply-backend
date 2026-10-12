package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;
import java.util.Optional;

@Schema(description = "Which part of a match in play we are in, read from the provider's status. HALF_TIME and "
        + "the three BREAK_ values are pauses; INTERRUPTED is a match halted on the pitch. The provider gives "
        + "every pause around extra time one status, so the three are told apart by the minute the clock "
        + "stopped at, which it reports without the added time: up to 90 is BREAK_BEFORE_EXTRA_TIME, up to "
        + "105 EXTRA_TIME_BREAK, past that BREAK_BEFORE_PENALTIES.")
public enum LivePeriod {

    FIRST_HALF, HALF_TIME, SECOND_HALF, BREAK_BEFORE_EXTRA_TIME, EXTRA_TIME, EXTRA_TIME_BREAK,
    BREAK_BEFORE_PENALTIES, PENALTIES, INTERRUPTED;

    private static final String EXTRA_TIME_PAUSE = "BT";
    private static final int END_OF_NORMAL_TIME = 90;
    private static final int END_OF_FIRST_EXTRA_HALF = 105;

    private static final Map<String, LivePeriod> BY_PROVIDER_STATUS = Map.of(
            "1H", FIRST_HALF,
            "HT", HALF_TIME,
            "2H", SECOND_HALF,
            "ET", EXTRA_TIME,
            "P", PENALTIES,
            "INT", INTERRUPTED,
            "SUSP", INTERRUPTED);

    public static Optional<LivePeriod> fromProviderStatus(String status, Integer elapsed) {
        if (EXTRA_TIME_PAUSE.equals(status)) {
            return Optional.of(extraTimePause(elapsed));
        }
        return Optional.ofNullable(status == null ? null : BY_PROVIDER_STATUS.get(status));
    }

    private static LivePeriod extraTimePause(Integer elapsed) {
        if (elapsed == null || elapsed <= END_OF_NORMAL_TIME) {
            return BREAK_BEFORE_EXTRA_TIME;
        }
        return elapsed <= END_OF_FIRST_EXTRA_HALF ? EXTRA_TIME_BREAK : BREAK_BEFORE_PENALTIES;
    }
}
