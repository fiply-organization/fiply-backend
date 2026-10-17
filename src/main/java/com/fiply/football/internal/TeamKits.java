package com.fiply.football.internal;

import com.fiply.football.FixtureLineups;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureSide;
import com.fiply.football.internal.domain.KitColors;
import com.fiply.football.internal.domain.TeamSeasonKit;
import com.fiply.football.internal.domain.TeamSeasonKitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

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

    static FixtureLineups.Kit matchKit(FixtureLineup lineup, FixtureLineups.Kit fallback) {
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

    record Defaults(Map<Key, TeamSeasonKit> kits) {

        FixtureLineups.Kit of(long teamApiId, FixtureSide side) {
            TeamSeasonKit kit = kits.get(new Key(teamApiId, side));
            if (kit == null) {
                kit = kits.get(new Key(teamApiId, side == FixtureSide.HOME ? FixtureSide.AWAY : FixtureSide.HOME));
            }
            return kit == null ? null : toKit(kit.outfieldKit(), kit.goalkeeperKit());
        }
    }
}
