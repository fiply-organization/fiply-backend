package com.fiply.users.internal.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(String fromName, String siteUrl, String logoUrl) {
}
