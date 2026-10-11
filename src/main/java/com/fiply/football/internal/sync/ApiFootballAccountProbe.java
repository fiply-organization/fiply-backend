package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.config.ApiFootballProperties;
import com.fiply.football.internal.client.dto.status.AccountStatus;
import com.fiply.football.internal.client.exception.ApiFootballAccessException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.gateway.AccountApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
@Slf4j
class ApiFootballAccountProbe {

    private final FootballSyncProperties syncProperties;
    private final ApiFootballProperties clientProperties;
    private final AccountApiClient accountApiClient;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void reportAccountOnStartup() {
        if (!syncProperties.isEnabled()) {
            return;
        }
        if (!clientProperties.hasKey()) {
            log.warn("API-Football key is not set — no football data will be synced. Set API_FOOTBALL_KEY.");
            return;
        }
        try {
            accountApiClient.status().ifPresentOrElse(this::report,
                    () -> log.warn("API-Football returned no account status"));
        } catch (ApiFootballAccessException e) {
            log.error("API-Football rejected our key — every sync will fail until it is replaced: {}", e.getMessage());
        } catch (ApiFootballException | RestClientException e) {
            log.warn("Could not read the API-Football account status: {}", e.getMessage());
        }
    }

    private void report(AccountStatus status) {
        AccountStatus.Subscription subscription = status.subscription();
        AccountStatus.Requests requests = status.requests();
        log.info("API-Football plan={} active={} requestsUsedToday={}/{}",
                subscription == null ? null : subscription.plan(),
                subscription == null ? null : subscription.active(),
                requests == null ? null : requests.current(),
                requests == null ? null : requests.limitDay());
        if (subscription != null && Boolean.FALSE.equals(subscription.active())) {
            log.error("API-Football subscription is not active — syncs will start failing");
        }
    }
}
