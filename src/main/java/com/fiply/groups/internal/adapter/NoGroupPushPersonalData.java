package com.fiply.groups.internal.adapter;

import com.fiply.groups.internal.NoGroupPushes;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class NoGroupPushPersonalData implements PersonalDataContributor {

    private final NoGroupPushes pushes;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        List<Reminder> reminders = pushes.sentAt(userId).stream().map(Reminder::new).toList();
        return new PersonalDataSection("noGroupPush", reminders);
    }

    private record Reminder(OffsetDateTime sentAt) {
    }
}
