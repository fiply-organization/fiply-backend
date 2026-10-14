package com.fiply.leaderboard.internal.port;

import com.fiply.shared.game.CompetitionSeason;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface PlayerTallyPort {

    Map<UUID, Tally> lifetime(Collection<UUID> userIds);

    Map<UUID, Tally> inSeasons(Collection<UUID> userIds, Collection<CompetitionSeason> seasons);

    Map<UUID, Tally> inSeasonsSettledBefore(Collection<UUID> userIds, Collection<CompetitionSeason> seasons,
                                            Instant settledBefore);

    Map<UUID, Map<CompetitionSeason, Long>> pointsPerSeason(Collection<UUID> userIds,
                                                            Collection<CompetitionSeason> seasons);

    record Tally(long points, long possible) {

        public static final Tally EMPTY = new Tally(0, 0);

        public Double accuracy() {
            return possible == 0 ? null : (double) points / possible;
        }
    }
}
