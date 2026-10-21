package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;

import java.util.Locale;
import java.util.Objects;

final class ProviderMatches {

    private static final String FRIENDLY_MARKER = "friendl";

    private ProviderMatches() {
    }

    static boolean finishedCompetitive(FixtureDto dto) {
        if (dto.fixture() == null || dto.fixture().id() == null || dto.fixture().date() == null
                || dto.fixture().status() == null) {
            return false;
        }
        if (FixtureStatus.parse(dto.fixture().status().shortStatus()).orElse(null) != FixtureStatus.FINISHED) {
            return false;
        }
        if (dto.league() == null || dto.league().id() == null || dto.league().name() == null
                || dto.league().name().toLowerCase(Locale.ROOT).contains(FRIENDLY_MARKER)) {
            return false;
        }
        if (dto.teams() == null || dto.teams().home() == null || dto.teams().away() == null) {
            return false;
        }
        Long home = dto.teams().home().id();
        Long away = dto.teams().away().id();
        return home != null && away != null && !Objects.equals(home, away);
    }
}
