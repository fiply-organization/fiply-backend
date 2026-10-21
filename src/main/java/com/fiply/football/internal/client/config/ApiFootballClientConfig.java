package com.fiply.football.internal.client.config;

import io.micrometer.observation.ObservationRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Slf4j
@Configuration
@EnableConfigurationProperties(ApiFootballProperties.class)
class ApiFootballClientConfig {

    private static final String API_KEY_HEADER = "x-apisports-key";

    @Bean
    RestClient apiFootballRestClient(ApiFootballProperties properties, ApiFootballQuota quota,
                                     ObservationRegistry observationRegistry) {
        if (!properties.hasKey()) {
            log.warn("API-Football key is blank — every call will be rejected. Set API_FOOTBALL_KEY.");
        }

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());

        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .defaultHeader(API_KEY_HEADER, properties.key() == null ? "" : properties.key())
                .requestFactory(requestFactory)
                .observationRegistry(observationRegistry)
                .requestInterceptor(new ApiFootballRateLimitInterceptor(properties.minRequestInterval(), quota))
                .build();
    }
}
