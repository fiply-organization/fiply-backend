package com.fiply.football.internal;

import com.fiply.football.FixtureLineups;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureSide;
import com.fiply.football.internal.domain.KitColors;
import com.fiply.football.internal.domain.TeamSeasonKit;
import com.fiply.football.internal.domain.TeamSeasonKitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
class TeamKits {

    private final TeamSeasonKitRepository kitRepository;

    Defaults defaultsOf(Collection<Long> teamApiIds, Integer seasonYear) {
        if (teamApiIds.isEmpty()) {
            return new Defaults(Map.of());
        }
        Map<Key, TeamSeasonKit> best = new HashMap<>();
        Comparator<TeamSeasonKit> preference = Comparator
                .comparing((TeamSeasonKit kit) -> seasonYear != null && seasonYear.equals(kit.getSeasonYear()))
                .thenComparing(TeamSeasonKit::getSeasonYear);
        for (TeamSeasonKit kit : kitRepository.findByTeamApiIdIn(teamApiIds)) {
            best.merge(new Key(kit.getTeam().getApiId(), kit.getKit()), kit,
                    (kept, candidate) -> preference.compare(candidate, kept) > 0 ? candidate : kept);
        }
        return new Defaults(best);
    }

    static MatchKits matchKits(FixtureLineup homeLineup, List<FixtureLineups.Kit> homeDefaults,
                               FixtureLineup awayLineup, List<FixtureLineups.Kit> awayDefaults) {
        List<FixtureLineups.Kit> homeOptions = options(homeLineup, homeDefaults);
        List<FixtureLineups.Kit> awayOptions = options(awayLineup, awayDefaults);
        return firstPair(homeOptions, awayOptions, KitContrast::clearlyDistinct)
                .or(() -> firstPair(homeOptions, awayOptions, KitContrast::distinct))
                .orElseGet(() -> new MatchKits(homeOptions.getFirst(), awayOptions.getFirst()));
    }

    private static Optional<MatchKits> firstPair(List<FixtureLineups.Kit> homeOptions,
                                                 List<FixtureLineups.Kit> awayOptions,
                                                 BiPredicate<FixtureLineups.Kit, FixtureLineups.Kit> apart) {
        for (FixtureLineups.Kit home : homeOptions) {
            for (FixtureLineups.Kit away : awayOptions) {
                if (apart.test(home, away)) {
                    return Optional.of(new MatchKits(home, away));
                }
            }
        }
        return Optional.empty();
    }

    private static List<FixtureLineups.Kit> options(FixtureLineup lineup, List<FixtureLineups.Kit> defaults) {
        if (defaults.isEmpty()) {
            List<FixtureLineups.Kit> none = new ArrayList<>();
            none.add(matchKit(lineup, null));
            return none;
        }
        boolean worn = lineup != null && lineup.outfieldKit() != null;
        return (worn ? defaults.subList(0, 1) : defaults).stream()
                .map(fallback -> matchKit(lineup, fallback))
                .toList();
    }

    private static FixtureLineups.Kit matchKit(FixtureLineup lineup, FixtureLineups.Kit fallback) {
        KitColors outfield = lineup == null ? null : lineup.outfieldKit();
        KitColors goalkeeper = lineup == null ? null : lineup.goalkeeperKit();
        return toKit(
                KitColors.orElse(outfield, fromKit(fallback == null ? null : fallback.outfield())),
                KitColors.orElse(goalkeeper, fromKit(fallback == null ? null : fallback.goalkeeper())));
    }

    private static FixtureLineups.Kit toKit(KitColors outfield, KitColors goalkeeper) {
        return outfield == null && goalkeeper == null ? null : new FixtureLineups.Kit(toColors(outfield), toColors(goalkeeper));
    }

    private static FixtureLineups.KitColors toColors(KitColors colors) {
        if (colors == null) {
            return null;
        }
        KitColors readable = colors.withReadableNumber();
        return new FixtureLineups.KitColors(readable.shirt(), readable.number(), readable.border());
    }

    private static KitColors fromKit(FixtureLineups.KitColors colors) {
        return colors == null ? null : new KitColors(colors.shirt(), colors.number(), colors.border());
    }

    private record Key(long teamApiId, FixtureSide side) {
    }

    record MatchKits(FixtureLineups.Kit home, FixtureLineups.Kit away) {
    }

    record Defaults(Map<Key, TeamSeasonKit> kits) {

        FixtureLineups.Kit of(long teamApiId, FixtureSide side) {
            List<FixtureLineups.Kit> options = options(teamApiId, side);
            return options.isEmpty() ? null : options.getFirst();
        }

        List<FixtureLineups.Kit> options(long teamApiId, FixtureSide side) {
            FixtureSide other = side == FixtureSide.HOME ? FixtureSide.AWAY : FixtureSide.HOME;
            return Stream.of(side, other)
                    .map(kitSide -> kits.get(new Key(teamApiId, kitSide)))
                    .filter(Objects::nonNull)
                    .map(kit -> toKit(kit.outfieldKit(), kit.goalkeeperKit()))
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
        }
    }
}
