package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.config.ApiFootballProperties;
import com.fiply.football.internal.client.dto.status.AccountStatus;
import com.fiply.football.internal.client.exception.ApiFootballAccessException;
import com.fiply.football.internal.gateway.AccountApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApiFootballAccountProbeTest {

    @Mock
    AccountApiClient accountApiClient;

    private static FootballSyncProperties sync(boolean enabled) {
        return new FootballSyncProperties(enabled, List.of(1001L),
                Duration.ofHours(2), Duration.ofHours(6), Duration.ofDays(3), 20);
    }

    private static ApiFootballProperties client(String key) {
        return new ApiFootballProperties(key, null, null, null, null, Duration.ZERO);
    }

    private ApiFootballAccountProbe probe(boolean syncEnabled, String key) {
        return new ApiFootballAccountProbe(sync(syncEnabled), client(key), accountApiClient);
    }

    @Test
    void aDisabledSyncDoesNotTouchTheProvider() {
        probe(false, "key").reportAccountOnStartup();

        verify(accountApiClient, never()).status();
    }

    @Test
    void aMissingKeyIsReportedWithoutCallingTheProvider() {
        probe(true, "  ").reportAccountOnStartup();

        verify(accountApiClient, never()).status();
    }

    @Test
    void aRejectedKeyDoesNotBringTheApplicationDown() {
        when(accountApiClient.status()).thenThrow(new ApiFootballAccessException("token rejected"));

        assertThatCode(() -> probe(true, "key").reportAccountOnStartup()).doesNotThrowAnyException();
    }

    @Test
    void aHealthyAccountIsReadOnceAtStartup() {
        when(accountApiClient.status()).thenReturn(Optional.of(new AccountStatus(
                new AccountStatus.Account("Karol", "Wojnar", "karol@example.com"),
                new AccountStatus.Subscription("Pro", "2027-01-01", true),
                new AccountStatus.Requests(1200, 7500))));

        probe(true, "key").reportAccountOnStartup();

        verify(accountApiClient).status();
    }
}
