package com.fiply.achievements.internal;

import com.fiply.achievements.internal.BadgeProperties.Challenge;
import com.fiply.achievements.internal.BadgesView.CurrentBadge;
import com.fiply.achievements.internal.BadgesView.EarnedBadge;
import com.fiply.achievements.internal.domain.PlayerBadge;
import com.fiply.achievements.internal.domain.PlayerBadgeRepository;
import com.fiply.achievements.internal.port.CurrentUserPort;
import com.fiply.achievements.internal.port.PlayerRecordPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class BadgeService {

    private static final String FOOTBALL = "football";

    private final PlayerBadgeRepository repository;
    private final PlayerRecordPort playerRecordPort;
    private final CurrentUserPort currentUserPort;
    private final BadgeProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final ZoneId zone;

    BadgeService(PlayerBadgeRepository repository, PlayerRecordPort playerRecordPort, CurrentUserPort currentUserPort,
                 BadgeProperties properties, ApplicationEventPublisher eventPublisher, Clock clock,
                 @Value("${app.display-zone:Europe/Warsaw}") String displayZone) {
        this.repository = repository;
        this.playerRecordPort = playerRecordPort;
        this.currentUserPort = currentUserPort;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.zone = ZoneId.of(displayZone);
    }

    @Transactional
    public void awardEarned(UUID userId) {
        repository.lockPlayer(userId);
        if (!playerRecordPort.isActive(userId)) {
            repository.deleteByUserId(userId);
            return;
        }
        Set<String> earned = repository.findByUserIdOrderByBadgeKeyDesc(userId).stream()
                .map(PlayerBadge::getBadgeKey)
                .collect(Collectors.toSet());
        YearMonth thisMonth = thisMonth();
        properties.challenges().stream()
                .filter(challenge -> !challenge.month().isAfter(thisMonth))
                .filter(challenge -> !earned.contains(challenge.key()))
                .filter(challenge -> progressOf(userId, challenge) >= challenge.target())
                .forEach(challenge -> award(userId, challenge));
    }

    @Transactional
    public BadgesView mine() {
        UUID userId = currentUserPort.currentUserId();
        Optional<Challenge> running = runningChallenge();
        List<EarnedBadge> earned = earnedBy(userId);
        if (running.isEmpty()) {
            return new BadgesView(null, earned);
        }
        Challenge challenge = running.get();
        Optional<EarnedBadge> badge = badgeOf(challenge, earned);
        long progress = badge.isPresent() ? challenge.target() : progressOf(userId, challenge);
        if (badge.isEmpty() && progress >= challenge.target()) {
            awardEarned(userId);
            earned = earnedBy(userId);
            badge = badgeOf(challenge, earned);
        }
        return new BadgesView(new CurrentBadge(
                challenge.key(),
                FOOTBALL,
                challenge.type(),
                badge.map(EarnedBadge::target).orElse(challenge.target()),
                badge.map(EarnedBadge::target).orElse((int) Math.min(progress, challenge.target())),
                badge.map(EarnedBadge::earnedAt).orElse(null),
                startOf(challenge.month().plusMonths(1))), earned);
    }

    @Transactional
    public void markSeen(Collection<String> keys) {
        repository.markSeen(currentUserPort.currentUserId(), keys, OffsetDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public List<EarnedBadge> earnedBy(UUID userId) {
        return repository.findByUserIdOrderByBadgeKeyDesc(userId).stream()
                .map(badge -> new EarnedBadge(badge.getBadgeKey(), badge.getSport(), badge.getChallengeType(),
                        badge.getTarget(), badge.getEarnedAt(), badge.getSeenAt() != null))
                .toList();
    }

    @Transactional(readOnly = true)
    public PlayerBadgesView of(UUID userId) {
        if (!playerRecordPort.isActive(userId)) {
            throw new PlayerNotVisibleException(userId);
        }
        return new PlayerBadgesView(earnedBy(userId).stream()
                .map(badge -> new PlayerBadgesView.PlayerEarnedBadge(badge.key(), badge.sport(), badge.type(),
                        badge.target(), badge.earnedAt()))
                .toList());
    }

    @Transactional
    public void forget(UUID userId) {
        repository.lockPlayer(userId);
        repository.deleteByUserId(userId);
    }

    private void award(UUID userId, Challenge challenge) {
        if (repository.earn(UUID.randomUUID(), userId, FOOTBALL, challenge.key(), challenge.type().name(),
                challenge.target(), OffsetDateTime.now(clock)) > 0) {
            eventPublisher.publishEvent(new BadgeEarned(userId, challenge.month()));
            log.info("Player {} earned the badge of {}", userId, challenge.key());
        }
    }

    private long progressOf(UUID userId, Challenge challenge) {
        OffsetDateTime from = startOf(challenge.month());
        OffsetDateTime until = startOf(challenge.month().plusMonths(1));
        return switch (challenge.type()) {
            case MATCHES_WITH_POINTS -> playerRecordPort.matchesWithPoints(userId, from, until);
            case SCORERS_HIT -> playerRecordPort.scorersHit(userId, from, until);
        };
    }

    private Optional<Challenge> runningChallenge() {
        YearMonth thisMonth = thisMonth();
        return properties.challenges().stream()
                .filter(challenge -> challenge.month().equals(thisMonth))
                .findFirst();
    }

    private static Optional<EarnedBadge> badgeOf(Challenge challenge, List<EarnedBadge> earned) {
        return earned.stream().filter(badge -> badge.key().equals(challenge.key())).findFirst();
    }

    private YearMonth thisMonth() {
        return YearMonth.now(clock.withZone(zone));
    }

    private OffsetDateTime startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(zone).toOffsetDateTime();
    }
}
