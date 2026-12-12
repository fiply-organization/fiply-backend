package com.fiply.notifications;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AnnouncementPushTest {

    @Test
    void onlyABuildThatKnowsTheAnnouncementTextsGetsOne() {
        PushMessage message = PushMessage.announcement(UUID.randomUUID(), "Przerwa", "W nocy przerwa techniczna.");

        assertThat(message.textFor(PushTexts.RANKS))
                .as("an older build would show the raw key, so it gets nothing")
                .isEmpty();
        assertThat(message.textFor(PushTexts.ANNOUNCEMENTS)).hasValueSatisfying(text -> {
            assertThat(text.titleKey()).isEqualTo("push_v2_announcement_title");
            assertThat(text.titleArgs()).containsExactly("Przerwa");
            assertThat(text.bodyArgs()).containsExactly("W nocy przerwa techniczna.");
        });
        assertThat(message.category()).isEqualTo(PushCategory.ANNOUNCEMENT);
    }
}
