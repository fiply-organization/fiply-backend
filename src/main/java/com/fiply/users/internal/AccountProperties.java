package com.fiply.users.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("app.account")
public record AccountProperties(Duration loginChangeInterval, Duration onboardingWindow, Duration abandonedSignUpTtl) {
}
