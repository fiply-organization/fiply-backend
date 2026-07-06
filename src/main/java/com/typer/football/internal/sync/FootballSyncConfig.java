package com.typer.football.internal.sync;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FootballSyncProperties.class)
class FootballSyncConfig {
}
