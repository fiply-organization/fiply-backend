package com.fiply.ranks.internal;

import com.fiply.ranks.RankFamily;
import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.domain.RankEvent;
import com.fiply.ranks.internal.domain.RankEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RankMilestones {

    static final Duration STILL_NEWS = Duration.ofDays(1);

    private final RankEventRepository events;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    void sync(UUID userId, String sport, RankSeason season, boolean carried, List<RankEngine.Change> changes) {
        if (!season.hasActs()) {
            return;
        }
        List<RankEvent> wanted = milestonesOf(userId, sport, season, carried, changes);
        List<RankEvent> stored = events.findByUserIdAndSportAndSeasonKeyAndKindInOrderByOccurredAtAscIdAsc(userId,
                sport, season.key(), RankEventType.MILESTONES);
        int kept = 0;
        while (kept < stored.size() && kept < wanted.size() && sameMilestone(stored.get(kept), wanted.get(kept))) {
            stored.get(kept).follow(wanted.get(kept));
            kept++;
        }
        if (kept < stored.size()) {
            events.deleteAllInBatch(stored.subList(kept, stored.size()));
        }
        List<RankEvent> added = wanted.subList(kept, wanted.size());
        if (added.isEmpty()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime newsSince = now.minus(STILL_NEWS);
        added.stream().filter(event -> event.getOccurredAt().isBefore(newsSince)).forEach(event -> event.markSeen(now));
        events.saveAll(added);
        added.stream()
                .filter(event -> event.getSeenAt() == null)
                .reduce((first, second) -> second)
                .ifPresent(event -> publisher.publishEvent(new RankMilestoneReached(event.getId(), userId,
                        season.key(), event.getKind(), event.getPreviousTier(), event.getTier())));
    }

    private static List<RankEvent> milestonesOf(UUID userId, String sport, RankSeason season, boolean carried,
                                                List<RankEngine.Change> changes) {
        List<RankEvent> milestones = new ArrayList<>();
        for (RankEngine.Change change : changes) {
            RankTier tier = RankEngine.tierOf(change.to());
            if (change.from() == null) {
                if (!carried) {
                    milestones.add(RankEvent.of(userId, sport, season.key(), RankEventType.FIRST_RANK, null, tier,
                            null, shown(change.barAfter()), change.at()));
                }
                continue;
            }
            RankTier previous = RankEngine.tierOf(change.from());
            if (familyOf(previous) != familyOf(tier)) {
                RankEventType kind = tier.ordinal() > previous.ordinal() ? RankEventType.PROMOTED : RankEventType.DEMOTED;
                milestones.add(RankEvent.of(userId, sport, season.key(), kind, previous, tier,
                        shown(change.barBefore()), shown(change.barAfter()), change.at()));
            }
        }
        return milestones;
    }

    private static int shown(double bar) {
        return (int) Math.floor(bar);
    }

    private static boolean sameMilestone(RankEvent stored, RankEvent replayed) {
        return stored.getKind() == replayed.getKind()
                && familyOf(stored.getPreviousTier()) == familyOf(replayed.getPreviousTier())
                && familyOf(stored.getTier()) == familyOf(replayed.getTier());
    }

    private static RankFamily familyOf(RankTier tier) {
        if (tier == null) {
            return null;
        }
        return Arrays.stream(RankFamily.values()).filter(family -> family.contains(tier)).findFirst().orElseThrow();
    }
}
