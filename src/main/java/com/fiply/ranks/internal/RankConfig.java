package com.fiply.ranks.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({RankProperties.class, RankAnnouncementProperties.class})
class RankConfig {
}
