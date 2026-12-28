package com.fiply.groups.internal.adapter;

import com.fiply.groups.internal.GroupInviters;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupInviterPersonalData implements PersonalDataContributor {

    private final GroupInviters inviters;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        List<FirstInvitation> invitations = inviters.firstInvitedAt(userId).stream().map(FirstInvitation::new).toList();
        return new PersonalDataSection("firstGroupInvitation", invitations);
    }

    private record FirstInvitation(OffsetDateTime firstInvitedAt) {
    }
}
