package com.typer.football.internal;

import com.typer.football.KnockoutRound;
import com.typer.football.internal.domain.SeasonRoundKickoff;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

record LeaguePhaseSchedule(OffsetDateTime leaguePhaseStartsAt, OffsetDateTime bracketStartsAt, boolean playOffsOver) {

    static final LeaguePhaseSchedule UNKNOWN = new LeaguePhaseSchedule(null, null, false);

    private static final Set<KnockoutRound> BRACKET = EnumSet.of(
            KnockoutRound.ROUND_OF_16, KnockoutRound.QUARTER_FINALS, KnockoutRound.SEMI_FINALS, KnockoutRound.FINAL);

    static LeaguePhaseSchedule of(Collection<SeasonRoundKickoff> fixtures) {
        OffsetDateTime leaguePhaseStart = earliest(fixtures.stream()
                .filter(fixture -> isLeaguePhaseRound(fixture.round()))
                .map(SeasonRoundKickoff::kickoffAt)
                .toList());
        OffsetDateTime bracketStart = earliest(fixtures.stream()
                .filter(fixture -> KnockoutRound.of(fixture.round()).filter(BRACKET::contains).isPresent())
                .map(SeasonRoundKickoff::kickoffAt)
                .toList());
        List<SeasonRoundKickoff> playOffs = leaguePhaseStart == null ? List.of() : fixtures.stream()
                .filter(fixture -> KnockoutRound.of(fixture.round()).filter(KnockoutRound.PLAY_OFF::equals).isPresent())
                .filter(fixture -> fixture.kickoffAt() != null && fixture.kickoffAt().isAfter(leaguePhaseStart))
                .toList();
        boolean playOffsOver = bracketStart != null
                || (!playOffs.isEmpty() && playOffs.stream().allMatch(fixture -> fixture.status().isSettled()));
        return new LeaguePhaseSchedule(leaguePhaseStart, bracketStart, playOffsOver);
    }

    private static boolean isLeaguePhaseRound(String round) {
        String normalized = Optional.ofNullable(round).orElse("").toLowerCase(Locale.ROOT);
        return normalized.contains("league stage") || normalized.contains("league phase");
    }

    private static OffsetDateTime earliest(List<OffsetDateTime> kickoffs) {
        return kickoffs.stream().filter(Objects::nonNull).min(OffsetDateTime::compareTo).orElse(null);
    }
}
