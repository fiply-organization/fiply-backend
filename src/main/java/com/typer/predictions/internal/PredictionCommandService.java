package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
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
    private final Clock clock;

    @Transactional
    public PredictionSummary savePrediction(long fixtureApiId, SavePredictionCommand command) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        if (isLocked(fixture)) {
            throw new PredictionLockedException(fixtureApiId);
        }
        validatePlayers(fixtureApiId, command);

        UUID userId = currentUserPort.currentUserId();
        Map<BetType, UserPrediction> existing = new EnumMap<>(BetType.class);
        repository.findByUserIdAndFixtureApiId(userId, fixtureApiId)
                .forEach(prediction -> existing.put(prediction.getType(), prediction));

        upsertOrRemoveExactScore(existing, userId, fixtureApiId, command);
        upsertOrRemovePlayer(existing, BetType.SCORER, userId, fixtureApiId, command.scorerPlayerId());
        upsertOrRemovePlayer(existing, BetType.ASSIST, userId, fixtureApiId, command.assistPlayerId());
        upsertOrRemoveCards(existing, userId, fixtureApiId, command);

        return PredictionSummary.of(fixtureApiId, command);
    }

    private boolean isLocked(FixturePort.FixtureView fixture) {
        return !fixture.upcoming() || !OffsetDateTime.now(clock).isBefore(fixture.kickoffAt());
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

    private void upsertOrRemoveExactScore(Map<BetType, UserPrediction> existing, UUID userId, long fixtureApiId, SavePredictionCommand command) {
        UserPrediction current = existing.get(BetType.EXACT_SCORE);
        if (!command.hasExactScore()) {
            if (current != null) {
                repository.delete(current);
            }
            return;
        }
        if (current == null) {
            repository.save(UserPrediction.exactScore(userId, fixtureApiId, command.homeGoals(), command.awayGoals()));
        } else {
            current.updateScore(command.homeGoals(), command.awayGoals());
        }
    }

    private void upsertOrRemovePlayer(Map<BetType, UserPrediction> existing, BetType type, UUID userId, long fixtureApiId, Long playerApiId) {
        UserPrediction current = existing.get(type);
        if (playerApiId == null) {
            if (current != null) {
                repository.delete(current);
            }
            return;
        }
        if (current == null) {
            repository.save(type == BetType.SCORER
                    ? UserPrediction.scorer(userId, fixtureApiId, playerApiId)
                    : UserPrediction.assist(userId, fixtureApiId, playerApiId));
        } else {
            current.updatePlayer(playerApiId);
        }
    }

    private void upsertOrRemoveCards(Map<BetType, UserPrediction> existing, UUID userId, long fixtureApiId, SavePredictionCommand command) {
        UserPrediction current = existing.get(BetType.CARDS);
        if (command.cardsBucket() == null) {
            if (current != null) {
                repository.delete(current);
            }
            return;
        }
        if (current == null) {
            repository.save(UserPrediction.cards(userId, fixtureApiId, command.cardsBucket()));
        } else {
            current.updateCards(command.cardsBucket());
        }
    }
}
