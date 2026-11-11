package com.fiply.predictions.internal;

import com.fiply.TestcontainersConfiguration;
import com.fiply.predictions.internal.domain.PickCounts;
import com.fiply.shared.game.CardsBucket;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
class PickTallyCacheTest {

    @Autowired
    CacheManager cacheManager;

    @Test
    void theTallyOfAMatchSurvivesTheRoundTrip() {
        FixturePickTally tally = new FixturePickTally(
                List.of(new PickCounts.ExactScore(2, 1, 96L), new PickCounts.ExactScore(null, null, 1L)),
                List.of(new PickCounts.Player(7001L, 40L)),
                List.of(),
                List.of(new PickCounts.Cards(CardsBucket.values()[0], 12L)));
        Cache cache = cacheManager.getCache(PredictionsCacheConfig.PICK_TALLIES);

        SerializationPair<Object> pair = ((RedisCache) cache).getCacheConfiguration().getValueSerializationPair();

        assertThat(pair.read(pair.write(tally))).isEqualTo(tally);
    }
}
