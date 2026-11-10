package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.prediction.PredictionDto;
import com.fiply.football.internal.domain.FixturePredictionRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.PredictionApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixturePredictionSyncServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-28T12:00:00Z");

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixturePredictionRepository predictionRepository;

    @Mock
    PredictionApiClient predictionApiClient;

    @Mock
    FixturePredictionSyncWriter writer;

    private FixturePredictionSyncService service;

    @BeforeEach
    void setUp() {
        service = new FixturePredictionSyncService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                fixtureRepository, predictionRepository, predictionApiClient, writer,
                Clock.fixed(NOW.toInstant(), ZoneOffset.UTC));
    }

    @Test
    void looksAWeekAheadForCandidates() {
        when(fixtureRepository.findPredictionCandidates(eq(NOW), eq(NOW.plusDays(7)), any())).thenReturn(List.of());

        service.syncPredictions();

        verify(predictionApiClient, never()).predictionByFixture(anyLong());
    }

    @Test
    void fetchesMissingAndStalePredictionsAndSkipsFreshOnes() {
        PredictionDto dto = new PredictionDto(null, null);
        when(fixtureRepository.findPredictionCandidates(eq(NOW), eq(NOW.plusDays(7)), any()))
                .thenReturn(List.of(1L, 2L));
        when(predictionRepository.findFreshFixtureApiIds(List.of(1L, 2L), NOW.minusHours(12)))
                .thenReturn(List.of(2L));
        when(predictionApiClient.predictionByFixture(1L)).thenReturn(Optional.of(dto));

        service.syncPredictions();

        verify(writer).upsertPrediction(1L, dto, NOW);
        verify(predictionApiClient, never()).predictionByFixture(2L);
    }

    @Test
    void aMatchTheProviderHasNoForecastForYetWaitsTheFullRefreshBeforeBeingAskedAgain() {
        when(fixtureRepository.findPredictionCandidates(eq(NOW), eq(NOW.plusDays(7)), any())).thenReturn(List.of(3L));
        when(predictionRepository.findFreshFixtureApiIds(List.of(3L), NOW.minusHours(12))).thenReturn(List.of());
        when(predictionApiClient.predictionByFixture(3L)).thenReturn(Optional.empty());

        service.syncPredictions();

        verify(writer).markUnavailable(3L, NOW);
    }
}
