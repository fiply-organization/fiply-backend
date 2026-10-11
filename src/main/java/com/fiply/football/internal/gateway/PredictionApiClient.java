package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.prediction.PredictionDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class PredictionApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<PredictionDto>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public Optional<PredictionDto> predictionByFixture(long fixtureApiId) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("fixture", String.valueOf(fixtureApiId));
        List<PredictionDto> predictions = client.get("/predictions", query, RESPONSE_TYPE).response();
        if (predictions == null || predictions.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(predictions.getFirst());
    }
}
