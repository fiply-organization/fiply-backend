package com.fiply.users.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({AccountProperties.class, AccountExportProperties.class})
class AccountConfig {
}
