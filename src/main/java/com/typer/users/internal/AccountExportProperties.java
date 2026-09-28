package com.typer.users.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("app.account.export")
public record AccountExportProperties(String linkBase, Duration linkTtl, Duration cooldown) {
}
