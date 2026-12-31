package com.fiply.achievements.internal;

import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import com.fiply.notifications.PushTexts;

import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class BadgePushes {

    private static final Locale POLISH = Locale.of("pl");

    private BadgePushes() {
    }

    static PushMessage earned(UUID userId, YearMonth month) {
        String monthName = month.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, POLISH);
        return PushMessage.richOnly(userId, PushCategory.BADGES,
                PushText.announcement("Nowa odznaka!",
                        "Zdobywasz odznakę za " + monthName + ". Zobacz, jak wygląda"),
                Map.of("type", "BADGE_EARNED", "badgeKey", month.toString()))
                .requiringPushTexts(PushTexts.ANNOUNCEMENTS);
    }
}
