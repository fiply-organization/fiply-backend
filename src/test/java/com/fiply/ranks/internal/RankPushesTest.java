package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RankPushesTest {

    @Test
    void rankNamesInPushesMatchTheOnesTheAppShows() {
        assertThat(RankPushes.name(RankTier.UNRANKED)).isEqualTo("Bez rangi");
        assertThat(RankPushes.name(RankTier.BRONZE_1)).isEqualTo("Brąz I");
        assertThat(RankPushes.name(RankTier.SILVER_3)).isEqualTo("Srebro III");
        assertThat(RankPushes.name(RankTier.GOLD_4)).isEqualTo("Złoto IV");
        assertThat(RankPushes.name(RankTier.PLATINUM_2)).isEqualTo("Platyna II");
        assertThat(RankPushes.name(RankTier.DIAMOND_5)).isEqualTo("Diament V");
        assertThat(RankPushes.name(RankTier.MASTER)).isEqualTo("Fiply Elite");
    }
}
