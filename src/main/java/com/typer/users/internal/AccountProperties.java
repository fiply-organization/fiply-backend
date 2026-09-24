package com.typer.users.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("app.account")
public record AccountProperties(Duration loginChangeInterval) {
}
