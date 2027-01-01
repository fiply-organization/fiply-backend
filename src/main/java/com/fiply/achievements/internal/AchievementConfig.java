package com.fiply.achievements.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AchievementProperties.class)
class AchievementConfig {
}
