package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.domain.PlayerRankSeason;
import com.fiply.ranks.internal.domain.PlayerRankSeasonRepository;
import com.fiply.ranks.internal.domain.RankEliteCut;
import com.fiply.ranks.internal.domain.RankEliteCutRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class RankElite {

    private final PlayerRankSeasonRepository playerSeasons;
    private final RankEliteCutRepository cuts;
    private final RankService rankService;
    private final RankCalendar calendar;
    private final RankProperties properties;
    private final Clock clock;

    @Transactional
    int cut() {
        Optional<RankSeason> season = calendar.seasonOn(calendar.today());
        if (season.isEmpty()) {
            return 0;
        }
        String sport = RankSport.STORED_FOOTBALL;
        String seasonKey = season.get().key();
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<PlayerRankSeason> pool = playerSeasons.elitePool(sport, seasonKey);
        List<UUID> moved = new ArrayList<>();
        for (int place = 0; place < pool.size(); place++) {
            PlayerRankSeason player = pool.get(place);
            boolean elite = place < properties.eliteSize();
            if (elite != (player.getTier() == RankTier.MASTER)) {
                cuts.save(RankEliteCut.of(player.getUserId(), sport, seasonKey, elite, now));
                moved.add(player.getUserId());
            }
        }
        moved.forEach(rankService::recalculate);
        return moved.size();
    }
}
