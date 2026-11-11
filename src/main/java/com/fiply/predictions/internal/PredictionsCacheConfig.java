package com.fiply.predictions.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

@Configuration
class PredictionsCacheConfig {

    static final String PICK_TALLIES = "predictions-pick-tallies";

    @Bean
    RedisCacheManagerBuilderCustomizer predictionCaches(RedisCacheConfiguration defaults, ObjectMapper objectMapper,
                                                        @Value("${app.cache.pick-tally-ttl:60s}") Duration ttl) {
        return builder -> builder.withCacheConfiguration(PICK_TALLIES, defaults.entryTtl(ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new JacksonJsonRedisSerializer<>(objectMapper, FixturePickTally.class))));
    }
}
