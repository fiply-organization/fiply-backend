package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.prediction.PredictionDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixturePrediction;
import com.fiply.football.internal.domain.FixturePredictionRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.function.Function;

@Component
@RequiredArgsConstructor
@Slf4j
class FixturePredictionSyncWriter {

    private final FixturePredictionRepository predictionRepository;
    private final FixtureRepository fixtureRepository;

    @Transactional
    public void markUnavailable(long fixtureApiId, OffsetDateTime fetchedAt) {
        fetched(fixtureApiId, fetchedAt);
    }

    @Transactional
    public void upsertPrediction(long fixtureApiId, PredictionDto dto, OffsetDateTime fetchedAt) {
        Optional<FixturePrediction> fetched = fetched(fixtureApiId, fetchedAt);
        if (fetched.isEmpty()) {
            return;
        }
        FixturePrediction prediction = fetched.get();

        PredictionDto.Predictions predictions = dto.predictions();
        prediction.updateOutcome(
                predictions == null || predictions.winner() == null ? null : predictions.winner().id(),
                predictions == null ? null : predictions.advice(),
                percent(predictions, PredictionDto.Predictions.Percent::home),
                percent(predictions, PredictionDto.Predictions.Percent::draw),
                percent(predictions, PredictionDto.Predictions.Percent::away));

        PredictionDto.Comparison comparison = dto.comparison();
        prediction.updateComparison(
                pair(comparison, PredictionDto.Comparison::form, true),
                pair(comparison, PredictionDto.Comparison::form, false),
                pair(comparison, PredictionDto.Comparison::att, true),
                pair(comparison, PredictionDto.Comparison::att, false),
                pair(comparison, PredictionDto.Comparison::def, true),
                pair(comparison, PredictionDto.Comparison::def, false),
                pair(comparison, PredictionDto.Comparison::poissonDistribution, true),
                pair(comparison, PredictionDto.Comparison::poissonDistribution, false),
                pair(comparison, PredictionDto.Comparison::h2h, true),
                pair(comparison, PredictionDto.Comparison::h2h, false),
                pair(comparison, PredictionDto.Comparison::goals, true),
                pair(comparison, PredictionDto.Comparison::goals, false),
                pair(comparison, PredictionDto.Comparison::total, true),
                pair(comparison, PredictionDto.Comparison::total, false));
    }

    private Optional<FixturePrediction> fetched(long fixtureApiId, OffsetDateTime fetchedAt) {
        Optional<Fixture> fixture = fixtureRepository.findDetailedByApiId(fixtureApiId);
        if (fixture.isEmpty()) {
            log.warn("Prediction skipped, fixture apiId={} is not synced yet", fixtureApiId);
            return Optional.empty();
        }
        FixturePrediction prediction = predictionRepository.findByFixture(fixture.get())
                .orElseGet(() -> predictionRepository.save(FixturePrediction.fromApi(fixture.get(), fetchedAt)));
        prediction.markFetched(fetchedAt);
        return Optional.of(prediction);
    }

    private static Integer percent(PredictionDto.Predictions predictions,
                                   Function<PredictionDto.Predictions.Percent, String> getter) {
        if (predictions == null || predictions.percent() == null) {
            return null;
        }
        return parsePercent(getter.apply(predictions.percent()));
    }

    private static Integer pair(PredictionDto.Comparison comparison,
                                Function<PredictionDto.Comparison, PredictionDto.Comparison.Pair> getter,
                                boolean home) {
        if (comparison == null) {
            return null;
        }
        PredictionDto.Comparison.Pair value = getter.apply(comparison);
        if (value == null) {
            return null;
        }
        return parsePercent(home ? value.home() : value.away());
    }

    private static Integer parsePercent(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.replace("%", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return (int) Math.round(Double.parseDouble(cleaned));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
