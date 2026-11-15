package com.fiply.football.internal.client.dto.status;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountStatus(
        Account account,
        Subscription subscription,
        Requests requests
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Account(String firstname, String lastname, @Nullable String email) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Subscription(String plan, String end, Boolean active) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Requests(Integer current, @JsonProperty("limit_day") Integer limitDay) {
    }
}
