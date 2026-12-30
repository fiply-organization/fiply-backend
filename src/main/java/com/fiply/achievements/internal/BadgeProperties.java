package com.fiply.achievements.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@ConfigurationProperties(prefix = "app.badges")
public record BadgeProperties(List<Challenge> challenges) {

    public BadgeProperties {
        challenges = challenges == null ? List.of() : List.copyOf(challenges);
        Set<YearMonth> months = new HashSet<>();
        for (Challenge challenge : challenges) {
            if (!months.add(challenge.month())) {
                throw new IllegalStateException("app.badges has two challenges for " + challenge.month());
            }
        }
    }

    public record Challenge(YearMonth month, BadgeChallengeType type, int target) {

        public Challenge {
            if (month == null || type == null || target < 1) {
                throw new IllegalStateException("A badge challenge needs a month, a type and a target of at least 1");
            }
        }

        String key() {
            return month.toString();
        }
    }
}
