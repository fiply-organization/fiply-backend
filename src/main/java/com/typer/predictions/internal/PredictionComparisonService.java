package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.predictions.internal.port.UserDirectoryPort;
import com.typer.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PredictionComparisonService {

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final GroupContextPort groupContextPort;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectoryPort;
    private final PredictionLock predictionLock;

    @Transactional(readOnly = true)
    public PredictionComparison compare(long fixtureApiId, UUID otherUserId) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        if (!predictionLock.othersCanSee(fixture)) {
            throw new PredictionsNotVisibleException(fixtureApiId);
        }
        UUID userId = currentUserPort.currentUserId();
        if (!groupContextPort.groupPeers(userId).contains(otherUserId)) {
            throw new UserNotVisibleException(otherUserId);
        }

        Map<BetType, UserPrediction> mine = byType(repository.findByUserIdAndFixtureApiId(userId, fixtureApiId));
        Map<BetType, UserPrediction> theirs = byType(repository.findByUserIdAndFixtureApiId(otherUserId, fixtureApiId));
        Map<Long, String> playerNames = fixturePort.playerNames(fixtureApiId, pickedPlayerIds(mine, theirs));
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(Set.of(userId, otherUserId));

        List<PredictionComparison.Row> rows = new ArrayList<>();
        for (BetType type : BetType.values()) {
            UserPrediction left = theirs.get(type);
            UserPrediction right = mine.get(type);
            if (left == null && right == null) {
                continue;
            }
            rows.add(new PredictionComparison.Row(type, toPick(left, playerNames), toPick(right, playerNames)));
        }
        return new PredictionComparison(
                fixtureApiId,
                true,
                toSide(otherUserId, profiles.get(otherUserId), theirs),
                toSide(userId, profiles.get(userId), mine),
                List.copyOf(rows));
    }

    private static Map<BetType, UserPrediction> byType(List<UserPrediction> predictions) {
        Map<BetType, UserPrediction> byType = new EnumMap<>(BetType.class);
        predictions.forEach(prediction -> byType.put(prediction.getBetType(), prediction));
        return byType;
    }

    private static Set<Long> pickedPlayerIds(Map<BetType, UserPrediction> mine, Map<BetType, UserPrediction> theirs) {
        return java.util.stream.Stream.concat(mine.values().stream(), theirs.values().stream())
                .map(UserPrediction::getPredictedPlayerApiId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private static PredictionComparison.Side toSide(UUID userId, UserDirectoryPort.PlayerProfile profile,
                                                    Map<BetType, UserPrediction> predictions) {
        boolean settled = predictions.values().stream()
                .anyMatch(prediction -> prediction.getResult() != PredictionResult.PENDING);
        Integer points = settled
                ? predictions.values().stream().mapToInt(UserPrediction::getGlobalPoints).sum()
                : null;
        return new PredictionComparison.Side(
                userId,
                profile == null ? null : profile.login(),
                profile == null ? null : profile.avatarUrl(),
                predictions.size(),
                MatchBets.TOTAL,
                points);
    }

    private static PredictionComparison.Pick toPick(UserPrediction prediction, Map<Long, String> playerNames) {
        if (prediction == null) {
            return null;
        }
        Long playerApiId = prediction.getPredictedPlayerApiId();
        boolean settled = prediction.getResult() != PredictionResult.PENDING;
        return new PredictionComparison.Pick(
                prediction.getPredictedHomeGoals(),
                prediction.getPredictedAwayGoals(),
                playerApiId == null ? null : new PredictionComparison.PlayerRef(playerApiId, playerNames.get(playerApiId)),
                prediction.getPredictedCardsBucket(),
                settled ? prediction.getOutcome() : null,
                settled ? prediction.getGlobalPoints() : null);
    }
}
