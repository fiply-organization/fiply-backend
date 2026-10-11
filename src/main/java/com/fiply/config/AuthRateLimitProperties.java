package com.fiply.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.auth.rate-limit")
public record AuthRateLimitProperties(int requests, Duration window) {
}
