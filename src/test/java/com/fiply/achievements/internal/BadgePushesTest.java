package com.fiply.achievements.internal;

import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class BadgePushesTest {

    private static final UUID PLAYER = UUID.fromString("97e00000-0000-0000-0000-0000000000b2");

    @Test
    void thePushCarriesTheWholeTextAndTheKeyOfTheBadge() {
        PushMessage push = BadgePushes.earned(PLAYER, YearMonth.of(2027, 1));

        assertThat(push.category()).isEqualTo(PushCategory.BADGES);
        assertThat(push.data()).isEqualTo(Map.of("type", "BADGE_EARNED", "badgeKey", "2027-01"));
        assertThat(push.textFor(3)).isEmpty();
        assertThat(push.textFor(4)).contains(new PushText(
                "push_v2_announcement_title", List.of("Nowa odznaka!"),
                "push_v2_announcement_body", List.of("Zdobywasz odznakę za styczeń. Zobacz, jak wygląda")));
    }

    @Test
    void everyMonthIsNamedInPolish() {
        assertThat(IntStream.rangeClosed(1, 12)
                .mapToObj(month -> BadgePushes.earned(PLAYER, YearMonth.of(2027, month)))
                .map(push -> push.richText().bodyArgs().getFirst())
                .map(body -> body.replace("Zdobywasz odznakę za ", "").replace(". Zobacz, jak wygląda", "")))
                .containsExactly("styczeń", "luty", "marzec", "kwiecień", "maj", "czerwiec", "lipiec", "sierpień",
                        "wrzesień", "październik", "listopad", "grudzień");
    }
}
