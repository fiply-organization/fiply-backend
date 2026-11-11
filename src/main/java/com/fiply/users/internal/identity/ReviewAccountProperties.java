package com.fiply.users.internal.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Locale;
import java.util.Optional;

@ConfigurationProperties(prefix = "app.auth.review")
public record ReviewAccountProperties(String email, String code) {

    public ReviewAccountProperties {
        email = email == null || email.isBlank() ? null : email.strip().toLowerCase(Locale.ROOT);
        code = code == null || code.isBlank() ? null : code.strip();
        if (email != null && (code == null || !code.matches("\\d{6}"))) {
            throw new IllegalStateException("AUTH_REVIEW_CODE must be six digits when AUTH_REVIEW_EMAIL is set");
        }
    }

    public boolean isReviewAccount(String address) {
        return email != null && address != null && email.equals(address.strip().toLowerCase(Locale.ROOT));
    }

    Optional<String> codeFor(String address) {
        return email != null && email.equals(address) ? Optional.of(code) : Optional.empty();
    }
}
