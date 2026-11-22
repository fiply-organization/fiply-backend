package com.fiply.petitions.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.petitions")
public record PetitionProperties(Duration confirmTtl, Duration resendSpacing, String turnstileSecret,
                                 int mailsPerHour, int mailsPerDay) {
}
