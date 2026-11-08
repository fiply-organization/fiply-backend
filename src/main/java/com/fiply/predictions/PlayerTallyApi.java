package com.fiply.predictions;

import com.fiply.shared.game.CountedSeason;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface PlayerTallyApi {

    Map<UUID, Tally> lifetime(Collection<UUID> userIds);

    Map<UUID, Tally> inSeasons(Collection<UUID> userIds, Collection<CountedSeason> seasons);

    Map<UUID, Map<CountedSeason, Long>> pointsPerSeason(Collection<UUID> userIds,
                                                            Collection<CountedSeason> seasons);

    record Tally(long points, long possible) {

        public static final Tally EMPTY = new Tally(0, 0);

        public Double accuracy() {
            return possible == 0 ? null : (double) points / possible;
        }
    }
}
