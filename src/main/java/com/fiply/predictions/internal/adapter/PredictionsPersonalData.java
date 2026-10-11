package com.fiply.predictions.internal.adapter;

import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PredictionsPersonalData implements PersonalDataContributor {

    private final UserPredictionRepository repository;

    @Override
    @Transactional(readOnly = true)
    public PersonalDataSection exportFor(UUID userId) {
        List<Bet> bets = repository.findByUserId(userId).stream()
                .map(PredictionsPersonalData::toBet)
                .toList();
        return new PersonalDataSection("predictions", bets);
    }

    private static Bet toBet(UserPrediction prediction) {
        return new Bet(
                prediction.getScope().name(),
                prediction.getFixtureApiId(),
                prediction.getLeagueApiId(),
                prediction.getSeasonYear(),
                prediction.getBetType() == null ? null : prediction.getBetType().name(),
                prediction.getMarketType() == null ? null : prediction.getMarketType().name(),
                prediction.getPredictedHomeGoals(),
                prediction.getPredictedAwayGoals(),
                prediction.getPredictedPlayerApiId(),
                prediction.getPredictedTeamApiId(),
                prediction.getPredictedCardsBucket() == null ? null : prediction.getPredictedCardsBucket().name(),
                prediction.getResult().name(),
                prediction.getOutcome() == null ? null : prediction.getOutcome().name(),
                prediction.getGlobalPoints(),
                prediction.getCreatedAt(),
                prediction.getSettledAt());
    }

    private record Bet(
            String scope,
            Long fixtureApiId,
            Long leagueApiId,
            Integer seasonYear,
            String betType,
            String marketType,
            Integer predictedHomeGoals,
            Integer predictedAwayGoals,
            Long predictedPlayerApiId,
            Long predictedTeamApiId,
            String predictedCardsBucket,
            String result,
            String outcome,
            int points,
            OffsetDateTime placedAt,
            OffsetDateTime settledAt) {
    }
}
