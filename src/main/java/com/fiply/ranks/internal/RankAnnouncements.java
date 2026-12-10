package com.fiply.ranks.internal;

import com.fiply.notifications.PushMessage;
import com.fiply.ranks.internal.domain.PlayerRankSeasonRepository;
import com.fiply.ranks.internal.domain.RankEvent;
import com.fiply.ranks.internal.domain.RankEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
class RankAnnouncements {

    static final int START_CATCH_UP_DAYS = 2;
    static final int END_CATCH_UP_DAYS = 3;

    private final PlayerRankSeasonRepository playerSeasons;
    private final RankEventRepository events;
    private final RankCalendar calendar;
    private final RankAnnouncementProperties properties;
    private final Clock clock;

    @Transactional
    public List<PushMessage> due() {
        LocalDate today = calendar.today();
        RankSeason latest = calendar.latestStarted(today);
        List<PushMessage> messages = new ArrayList<>();
        for (RankSeason season : List.of(calendar.previous(latest), latest)) {
            if (!season.hasActs()) {
                continue;
            }
            if (within(today, season.startsOn(), START_CATCH_UP_DAYS) && claim(season, "STARTED")) {
                messages.addAll(started(season));
            }
            long daysLeft = ChronoUnit.DAYS.between(today, season.lastDay());
            if (season.contains(today) && daysLeft <= properties.reminderDays() && claim(season, "ENDING")) {
                messages.addAll(ending(season, daysLeft));
            }
            if (within(today, season.endsExclusive(), END_CATCH_UP_DAYS) && claim(season, "ENDED")) {
                messages.addAll(ended(season));
            }
        }
        return messages;
    }

    private List<PushMessage> started(RankSeason season) {
        RankSeason previous = calendar.previous(season);
        OffsetDateTime activeSince = calendar.endOf(previous).atZone(calendar.zone()).toOffsetDateTime()
                .minusDays(properties.audienceDays());
        return playerSeasons.playersActiveSince(RankSport.STORED_FOOTBALL, previous.key(), activeSince).stream()
                .map(userId -> RankPushes.actStarted(userId, season))
                .toList();
    }

    private List<PushMessage> ending(RankSeason season, long daysLeft) {
        return playerSeasons.playersOf(RankSport.STORED_FOOTBALL, season.key()).stream()
                .map(userId -> RankPushes.actEnding(userId, season, daysLeft))
                .toList();
    }

    private List<PushMessage> ended(RankSeason season) {
        RankEventType kind = season.opensTheYear() ? RankEventType.ACT_ENDED : RankEventType.SEASON_ENDED;
        events.recordSeasonEnd(RankSport.STORED_FOOTBALL, season.key(), kind.name(), OffsetDateTime.now(clock));
        LocalDate nextStart = calendar.nextStart(season.lastDay());
        List<PushMessage> messages = new ArrayList<>();
        for (RankEvent event : events.findBySportAndSeasonKeyAndKind(RankSport.STORED_FOOTBALL, season.key(), kind)) {
            messages.add(kind == RankEventType.ACT_ENDED
                    ? RankPushes.actEnded(event.getUserId(), event.getId(), season, event.getTier(), nextStart)
                    : RankPushes.seasonEnded(event.getUserId(), event.getId(), season, event.getTier(), nextStart));
        }
        return messages;
    }

    private boolean claim(RankSeason season, String kind) {
        return events.claimAnnouncement(RankSport.STORED_FOOTBALL, season.key(), kind, OffsetDateTime.now(clock)) == 1;
    }

    private static boolean within(LocalDate today, LocalDate from, int catchUpDays) {
        return !today.isBefore(from) && !today.isAfter(from.plusDays(catchUpDays));
    }
}
