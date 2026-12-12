package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import com.fiply.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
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
    private final UserDirectoryPort userDirectoryPort;

    @Transactional
    public PredictionSummary savePrediction(long fixtureApiId, SavePredictionCommand command) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        UUID userId = currentUserPort.currentUserId();
        if (!userDirectoryPort.hasChosenNickname(userId)) {
            throw new NicknameRequiredException(userId);
        }
        if (predictionLock.isLocked(fixture)) {
            throw new PredictionLockedException(fixtureApiId);
        }
        Map<BetType, UserPrediction> existing = new EnumMap<>(BetType.class);
        List<UserPrediction> mine = repository.findByUserIdAndFixtureApiId(userId, fixtureApiId);
        clearLeftoversOfAPostponement(mine);
        mine.stream()
                .filter(prediction -> !prediction.isHeld())
                .forEach(prediction -> existing.put(prediction.getBetType(), prediction));
        validatePlayers(fixtureApiId, command, existing);

        upsertExactScore(existing, userId, fixture, command);
        upsertPlayer(existing, BetType.SCORER, userId, fixture, command.scorer());
        upsertPlayer(existing, BetType.ASSIST, userId, fixture, command.assist());
        upsertCards(existing, userId, fixture, command);

        return PredictionSummary.of(fixtureApiId, existing);
    }

    private void clearLeftoversOfAPostponement(List<UserPrediction> mine) {
        List<UserPrediction> held = mine.stream().filter(UserPrediction::isHeld).toList();
        if (held.isEmpty()) {
            return;
        }
        repository.deleteAll(held);
        repository.flush();
    }

    private void validatePlayers(long fixtureApiId, SavePredictionCommand command,
                                 Map<BetType, UserPrediction> existing) {
        Long scorer = changedPlayer(existing.get(BetType.SCORER), command.scorer());
        Long assist = changedPlayer(existing.get(BetType.ASSIST), command.assist());
        if (scorer == null && assist == null) {
            return;
        }
        Set<Long> squad = fixturePort.squadPlayerApiIds(fixtureApiId);
        requireInSquad(squad, scorer);
        requireInSquad(squad, assist);
    }

    private static Long changedPlayer(UserPrediction current, SavePredictionCommand.PlayerPick pick) {
        if (pick == null || pick.isNobody()) {
            return null;
        }
        if (current != null && pick.playerApiId().equals(current.getPredictedPlayerApiId())) {
            return null;
        }
        return pick.playerApiId();
    }

    private void requireInSquad(Set<Long> squad, Long playerApiId) {
        if (playerApiId != null && !squad.contains(playerApiId)) {
            throw new InvalidPredictionException("Player " + playerApiId + " is not in either squad");
        }
    }

    private void upsertExactScore(Map<BetType, UserPrediction> existing, UUID userId,
                                  FixturePort.FixtureView fixture, SavePredictionCommand command) {
        if (!command.hasExactScore()) {
            return;
        }
        UserPrediction current = existing.get(BetType.EXACT_SCORE);
        if (current == null) {
            existing.put(BetType.EXACT_SCORE, save(UserPrediction.exactScore(
                    userId, fixture.apiId(), command.homeGoals(), command.awayGoals()), fixture));
        } else {
            current.updateScore(command.homeGoals(), command.awayGoals());
        }
    }

    private void upsertPlayer(Map<BetType, UserPrediction> existing, BetType type, UUID userId,
                              FixturePort.FixtureView fixture, SavePredictionCommand.PlayerPick pick) {
        if (pick == null) {
            return;
        }
        UserPrediction current = existing.get(type);
        if (current == null) {
            existing.put(type, save(placedPick(type, userId, fixture.apiId(), pick), fixture));
        } else if (pick.isNobody()) {
            current.pickNobody();
        } else {
            current.updatePlayer(pick.playerApiId());
        }
    }

    private static UserPrediction placedPick(BetType type, UUID userId, long fixtureApiId,
                                             SavePredictionCommand.PlayerPick pick) {
        if (pick.isNobody()) {
            return UserPrediction.nobody(userId, fixtureApiId, type);
        }
        return type == BetType.SCORER
                ? UserPrediction.scorer(userId, fixtureApiId, pick.playerApiId())
                : UserPrediction.assist(userId, fixtureApiId, pick.playerApiId());
    }

    private void upsertCards(Map<BetType, UserPrediction> existing, UUID userId,
                             FixturePort.FixtureView fixture, SavePredictionCommand command) {
        if (command.cardsBucket() == null) {
            return;
        }
        UserPrediction current = existing.get(BetType.CARDS);
        if (current == null) {
            existing.put(BetType.CARDS, save(UserPrediction.cards(userId, fixture.apiId(), command.cardsBucket()), fixture));
        } else {
            current.updateCards(command.cardsBucket());
        }
    }

    private UserPrediction save(UserPrediction prediction, FixturePort.FixtureView fixture) {
        UserPrediction placed = prediction
                .inCompetition(fixture.leagueApiId(), fixture.seasonYear())
                .kickingOffAt(fixture.kickoffAt());
        repository.save(placed);
        return placed;
    }
}
