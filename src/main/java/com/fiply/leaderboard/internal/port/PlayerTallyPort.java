package com.fiply.leaderboard.internal.port;

import com.fiply.shared.game.CountedSeason;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface PlayerTallyPort {

    Map<UUID, Tally> inSeasons(Collection<UUID> userIds, Collection<CountedSeason> seasons);

    Map<UUID, Map<CountedSeason, Long>> pointsPerSeason(Collection<UUID> userIds,
                                                            Collection<CountedSeason> seasons);

    record Tally(long points, long possible) {

        public Double accuracy() {
            return possible == 0 ? null : (double) points / possible;
        }
    }
}
