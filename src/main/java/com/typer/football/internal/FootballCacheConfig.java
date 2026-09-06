package com.typer.football.internal;

import com.typer.football.BracketView;
import com.typer.football.CompetitionLeaders;
import com.typer.football.FixtureForm;
import com.typer.football.FixtureLineups;
import com.typer.football.FixtureStatistics;
import com.typer.football.PlayerCandidate;
import com.typer.football.StandingRow;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.type.TypeFactory;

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

    @Bean
    RedisCacheManagerBuilderCustomizer catalogCaches(RedisCacheConfiguration defaults, ObjectMapper objectMapper) {
        TypeFactory types = objectMapper.getTypeFactory();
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
                        typed(defaults, objectMapper, types.constructType(BracketView.class)));
    }

    private static RedisCacheConfiguration typed(RedisCacheConfiguration defaults, ObjectMapper objectMapper,
                                                 JavaType type) {
        return defaults.serializeValuesWith(RedisSerializationContext.SerializationPair
                .fromSerializer(new JacksonJsonRedisSerializer<>(objectMapper, type)));
    }
}
