package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PredictionCommandService {

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final CurrentUserPort currentUserPort;
    private final PredictionLock predictionLock;

    @Transactional
    public PredictionSummary savePrediction(long fixtureApiId, SavePredictionCommand command) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        if (predictionLock.isLocked(fixture)) {
            throw new PredictionLockedException(fixtureApiId);
        }
        validatePlayers(fixtureApiId, command);

        UUID userId = currentUserPort.currentUserId();
        Map<BetType, UserPrediction> existing = new EnumMap<>(BetType.class);
        repository.findByUserIdAndFixtureApiId(userId, fixtureApiId)
                .forEach(prediction -> existing.put(prediction.getBetType(), prediction));

        upsertOrRemoveExactScore(existing, userId, fixture, command);
        upsertOrRemovePlayer(existing, BetType.SCORER, userId, fixture, command.scorerPlayerId());
        upsertOrRemovePlayer(existing, BetType.ASSIST, userId, fixture, command.assistPlayerId());
        upsertOrRemoveCards(existing, userId, fixture, command);

        return PredictionSummary.of(fixtureApiId, command);
    }

    private void validatePlayers(long fixtureApiId, SavePredictionCommand command) {
        if (command.scorerPlayerId() == null && command.assistPlayerId() == null) {
            return;
        }
        Set<Long> squad = fixturePort.squadPlayerApiIds(fixtureApiId);
        requireInSquad(squad, command.scorerPlayerId());
        requireInSquad(squad, command.assistPlayerId());
    }

    private void requireInSquad(Set<Long> squad, Long playerApiId) {
        if (playerApiId != null && !squad.contains(playerApiId)) {
            throw new InvalidPredictionException("Player " + playerApiId + " is not in either squad");
        }
    }

    private void upsertOrRemoveExactScore(Map<BetType, UserPrediction> existing, UUID userId,
                                          FixturePort.FixtureView fixture, SavePredictionCommand command) {
        UserPrediction current = existing.get(BetType.EXACT_SCORE);
        if (!command.hasExactScore()) {
            if (current != null) {
                repository.delete(current);
            }
            return;
        }
        if (current == null) {
            save(UserPrediction.exactScore(userId, fixture.apiId(), command.homeGoals(), command.awayGoals()), fixture);
        } else {
            current.updateScore(command.homeGoals(), command.awayGoals());
        }
    }

    private void upsertOrRemovePlayer(Map<BetType, UserPrediction> existing, BetType type, UUID userId,
                                      FixturePort.FixtureView fixture, Long playerApiId) {
        UserPrediction current = existing.get(type);
        if (playerApiId == null) {
            if (current != null) {
                repository.delete(current);
            }
            return;
        }
        if (current == null) {
            save(type == BetType.SCORER
                    ? UserPrediction.scorer(userId, fixture.apiId(), playerApiId)
                    : UserPrediction.assist(userId, fixture.apiId(), playerApiId), fixture);
        } else {
            current.updatePlayer(playerApiId);
        }
    }

    private void upsertOrRemoveCards(Map<BetType, UserPrediction> existing, UUID userId,
                                     FixturePort.FixtureView fixture, SavePredictionCommand command) {
        UserPrediction current = existing.get(BetType.CARDS);
        if (command.cardsBucket() == null) {
            if (current != null) {
                repository.delete(current);
            }
            return;
        }
        if (current == null) {
            save(UserPrediction.cards(userId, fixture.apiId(), command.cardsBucket()), fixture);
        } else {
            current.updateCards(command.cardsBucket());
        }
    }

    private void save(UserPrediction prediction, FixturePort.FixtureView fixture) {
        repository.save(prediction
                .inCompetition(fixture.leagueApiId())
                .kickingOffAt(fixture.kickoffAt()));
    }
}
