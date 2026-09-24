package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PredictionTally;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.predictions.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlayerComparisonService {

    private final UserPredictionRepository repository;
    private final GroupContextPort groupContextPort;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectoryPort;

    @Transactional(readOnly = true)
    public PlayerComparison compare(UUID otherUserId) {
        UUID userId = currentUserPort.currentUserId();
        if (userId.equals(otherUserId) || !groupContextPort.groupPeers(userId).contains(otherUserId)) {
            throw new UserNotVisibleException(otherUserId);
        }
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(Set.of(userId, otherUserId));
        return new PlayerComparison(
                side(userId, profiles),
                side(otherUserId, profiles));
    }

    private PlayerComparison.Side side(UUID userId, Map<UUID, UserDirectoryPort.PlayerProfile> profiles) {
        PredictionTally tally = repository.tallyByUser(userId);
        UserDirectoryPort.PlayerProfile profile = profiles.get(userId);
        return new PlayerComparison.Side(
                userId,
                profile == null ? null : profile.login(),
                profile == null ? null : profile.avatarUrl(),
                tally.settled(),
                tally.settled() == 0 ? null : (double) tally.won() / tally.settled(),
                tally.points());
    }
}
