package com.fiply.achievements.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(BadgeProperties.class)
class BadgeConfig {
}
