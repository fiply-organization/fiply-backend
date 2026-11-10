package com.fiply.football.internal;

import com.fiply.football.BracketView;
import com.fiply.football.CompetitionInfo;
import com.fiply.football.CompetitionLeaders;
import com.fiply.football.FixtureForm;
import com.fiply.football.FixtureInfo;
import com.fiply.football.FixtureLineups;
import com.fiply.football.FixtureStatistics;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.StandingRow;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.type.TypeFactory;

import java.time.Duration;
import java.util.List;

@Configuration
class FootballCacheConfig {

    static final String FIXTURE_SQUADS = "catalog-fixture-squads";
    static final String FIXTURE_LINEUPS = "catalog-fixture-lineups";
    static final String FIXTURE_STATISTICS = "catalog-fixture-statistics";
    static final String FIXTURE_FORM = "catalog-fixture-form";
    static final String COMPETITION_LEADERS = "catalog-competition-leaders";
    static final String COMPETITION_STANDINGS = "catalog-competition-standings";
    static final String COMPETITION_BRACKET = "catalog-competition-bracket";
    static final String FIXTURE_DAY = "catalog-fixture-day";
    static final String FIXTURE_MONTH = "catalog-fixture-month";
    static final String COMPETITIONS = "catalog-competitions";

    @Bean
    RedisCacheManagerBuilderCustomizer catalogCaches(RedisCacheConfiguration defaults, ObjectMapper objectMapper,
                                                     @Value("${app.cache.fixture-list-ttl:15s}") Duration listTtl) {
        TypeFactory types = objectMapper.getTypeFactory();
        RedisCacheConfiguration fixtureList = typed(defaults, objectMapper,
                types.constructCollectionType(List.class, FixtureInfo.class)).entryTtl(listTtl);
        return builder -> builder
                .withCacheConfiguration(FIXTURE_SQUADS,
                        typed(defaults, objectMapper, types.constructCollectionType(List.class, PlayerCandidate.class)))
                .withCacheConfiguration(FIXTURE_LINEUPS,
                        typed(defaults, objectMapper, types.constructType(FixtureLineups.class)))
                .withCacheConfiguration(FIXTURE_STATISTICS,
                        typed(defaults, objectMapper, types.constructType(FixtureStatistics.class)))
                .withCacheConfiguration(FIXTURE_FORM,
                        typed(defaults, objectMapper, types.constructType(FixtureForm.class)))
                .withCacheConfiguration(COMPETITION_LEADERS,
                        typed(defaults, objectMapper, types.constructType(CompetitionLeaders.class)))
                .withCacheConfiguration(COMPETITION_STANDINGS,
                        typed(defaults, objectMapper, types.constructCollectionType(List.class, StandingRow.class)))
                .withCacheConfiguration(COMPETITION_BRACKET,
                        typed(defaults, objectMapper, types.constructType(BracketView.class)))
                .withCacheConfiguration(COMPETITIONS,
                        typed(defaults, objectMapper, types.constructCollectionType(List.class, CompetitionInfo.class)))
                .withCacheConfiguration(FIXTURE_DAY, fixtureList)
                .withCacheConfiguration(FIXTURE_MONTH, fixtureList);
    }

    private static RedisCacheConfiguration typed(RedisCacheConfiguration defaults, ObjectMapper objectMapper,
                                                 JavaType type) {
        return defaults.serializeValuesWith(RedisSerializationContext.SerializationPair
                .fromSerializer(new JacksonJsonRedisSerializer<>(objectMapper, type)));
    }
}
