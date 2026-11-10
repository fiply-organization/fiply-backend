package com.fiply.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.convert.ConversionService;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class CacheErrorFallbackTest {

    @Test
    void aCacheThatCannotBeReachedFallsBackToTheMethod() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(Setup.class)) {
            Catalog catalog = context.getBean(Catalog.class);

            assertThat(catalog.read()).isEqualTo("from the database");
            assertThat(catalog.read()).isEqualTo("from the database");
            assertThat(catalog.calls()).as("every read reaches the database while the cache is down").isEqualTo(2);
        }
    }

    @Configuration
    @Import(CacheConfig.class)
    static class Setup {

        @Bean
        static PropertySourcesPlaceholderConfigurer placeholders() {
            return new PropertySourcesPlaceholderConfigurer();
        }

        @Bean
        static ConversionService conversionService() {
            return ApplicationConversionService.getSharedInstance();
        }

        @Bean
        CacheManager cacheManager() {
            return new CacheManager() {
                @Override
                public Cache getCache(String name) {
                    return new Unreachable(name);
                }

                @Override
                public List<String> getCacheNames() {
                    return List.of("catalog");
                }
            };
        }

        @Bean
        Catalog catalog() {
            return new Catalog();
        }
    }

    static class Catalog {

        private final AtomicInteger calls = new AtomicInteger();

        public int calls() {
            return calls.get();
        }

        @Cacheable(cacheNames = "catalog", key = "'all'")
        public String read() {
            calls.incrementAndGet();
            return "from the database";
        }
    }

    static class Unreachable extends ConcurrentMapCache {

        Unreachable(String name) {
            super(name);
        }

        @Override
        public ValueWrapper get(Object key) {
            throw new IllegalStateException("Redis is down");
        }

        @Override
        public <T> T get(Object key, Callable<T> valueLoader) {
            throw new IllegalStateException("Redis is down");
        }

        @Override
        public void put(Object key, Object value) {
            throw new IllegalStateException("Redis is down");
        }
    }
}
