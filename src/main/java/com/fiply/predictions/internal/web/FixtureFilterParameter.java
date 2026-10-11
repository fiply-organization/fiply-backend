package com.fiply.predictions.internal.web;

final class FixtureFilterParameter {

    static final String DESCRIPTION = "Which matches to keep, by the caller's own bets (default ALL). "
            + "TO_PREDICT: not started yet and not every market picked. "
            + "LIVE: in play. "
            + "PLACED: every market the match offers picked, in any phase, never a cancelled match. "
            + "RESOLVED: finished or cancelled, with at least one of the caller's bets on it";

    private FixtureFilterParameter() {
    }
}
