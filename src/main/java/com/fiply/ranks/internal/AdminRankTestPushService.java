package com.fiply.ranks.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushMessage;
import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.port.CurrentUserPort;
import com.fiply.shared.events.AdminActionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminRankTestPushService {

    private static final long DAYS_LEFT = 3;

    private final RankCalendar calendar;
    private final NotificationsApi notifications;
    private final CurrentUserPort currentUserPort;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final Clock clock;

    public List<String> sendEveryKind(UUID userId) {
        UUID adminId = currentUserPort.currentUserId();
        int year = Math.max(calendar.today().getYear(), RankCalendar.FIRST_YEAR_OF_ACTS);
        RankSeason actOne = calendar.spring(year);
        RankSeason actTwo = calendar.autumn(year);
        List<PushMessage> pushes = List.of(
                RankPushes.milestone(userId, RankEventType.FIRST_RANK, actOne.key(), null, RankTier.UNRANKED,
                        RankTier.SILVER_3),
                RankPushes.milestone(userId, RankEventType.PROMOTED, actOne.key(), null, RankTier.DIAMOND_5,
                        RankTier.MASTER),
                RankPushes.milestone(userId, RankEventType.DEMOTED, actOne.key(), null, RankTier.GOLD_1,
                        RankTier.SILVER_4),
                RankPushes.actStarted(userId, actOne),
                RankPushes.actEnding(userId, actOne, DAYS_LEFT),
                RankPushes.actEnded(userId, null, actOne, RankTier.PLATINUM_2, actTwo.startsOn()),
                RankPushes.seasonEnded(userId, null, actTwo, RankTier.MASTER, calendar.spring(year + 1).startsOn()));
        notifications.send(pushes);
        List<String> types = pushes.stream().map(push -> push.data().get("type")).toList();
        transactions.executeWithoutResult(status -> eventPublisher.publishEvent(AdminActionEvent.of(adminId,
                "TEST_RANK_PUSHES", "USER", userId, String.join(", ", types), OffsetDateTime.now(clock))));
        log.info("Admin {} sent {} test rank pushes to user {}", adminId, types.size(), userId);
        return types;
    }
}
