package com.fiply.ranks.internal;

import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import com.fiply.notifications.PushTexts;
import com.fiply.ranks.RankTier;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class RankPushes {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM");

    private RankPushes() {
    }

    static PushMessage milestone(RankMilestoneReached event) {
        return switch (event.kind()) {
            case FIRST_RANK -> message(event.userId(), "push_v2_rank_first", "RANK_FIRST", event.seasonKey(),
                    event.eventId(), List.of(name(event.tier())));
            case PROMOTED -> message(event.userId(), "push_v2_rank_up", "RANK_UP", event.seasonKey(),
                    event.eventId(), List.of(name(event.previousTier()), name(event.tier())));
            case DEMOTED -> message(event.userId(), "push_v2_rank_down", "RANK_DOWN", event.seasonKey(),
                    event.eventId(), List.of(name(event.previousTier()), name(event.tier())));
            case ACT_ENDED, SEASON_ENDED -> throw new IllegalArgumentException("Not a milestone: " + event.kind());
        };
    }

    static PushMessage actStarted(UUID userId, RankSeason season) {
        return message(userId, "push_v2_act_started", "ACT_STARTED", season.key(), null,
                List.of(year(season), act(season), day(season.lastDay())));
    }

    static PushMessage actEnding(UUID userId, RankSeason season, long daysLeft) {
        return message(userId, "push_v2_act_ending", "ACT_ENDING", season.key(), null,
                List.of(year(season), act(season), String.valueOf(daysLeft), day(season.lastDay())));
    }

    static PushMessage actEnded(UUID userId, long eventId, RankSeason season, RankTier tier, LocalDate nextStart) {
        return message(userId, "push_v2_act_ended", "ACT_ENDED", season.key(), eventId,
                List.of(year(season), act(season), name(tier), day(nextStart)));
    }

    static PushMessage seasonEnded(UUID userId, long eventId, RankSeason season, RankTier tier, LocalDate nextStart) {
        return message(userId, "push_v2_season_ended", "SEASON_ENDED", season.key(), eventId,
                List.of(year(season), name(tier), day(nextStart)));
    }

    static String name(RankTier tier) {
        if (tier == RankTier.UNRANKED) {
            return "Bez rangi";
        }
        if (tier == RankTier.MASTER) {
            return "Mistrz";
        }
        String id = tier.name();
        String metal = switch (id.substring(0, id.indexOf('_'))) {
            case "BRONZE" -> "Brąz";
            case "SILVER" -> "Srebro";
            case "GOLD" -> "Złoto";
            case "PLATINUM" -> "Platyna";
            case "DIAMOND" -> "Diament";
            default -> throw new IllegalArgumentException("Unknown metal: " + id);
        };
        return metal + " " + id.substring(id.indexOf('_') + 1);
    }

    private static PushMessage message(UUID userId, String key, String type, String seasonKey, Long eventId,
                                       List<String> args) {
        Map<String, String> data = new HashMap<>();
        data.put("type", type);
        data.put("seasonKey", seasonKey);
        if (eventId != null) {
            data.put("eventId", String.valueOf(eventId));
        }
        return PushMessage.richOnly(userId, PushCategory.RANKS,
                PushText.of(key + "_title", args, key + "_body", args), data).requiringPushTexts(PushTexts.RANKS);
    }

    private static String year(RankSeason season) {
        return String.valueOf(season.year());
    }

    private static String act(RankSeason season) {
        return season.act() == 1 ? "I" : "II";
    }

    private static String day(LocalDate date) {
        return DAY.format(date);
    }
}
