package com.fiply.groups.internal.adapter;

import com.fiply.groups.internal.domain.MemberInvitation;
import com.fiply.groups.internal.domain.MemberInvitationRepository;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
class GroupInvitationsPersonalData implements PersonalDataContributor {

    private final MemberInvitationRepository invitationRepository;

    @Override
    @Transactional(readOnly = true)
    public PersonalDataSection exportFor(UUID userId) {
        List<Invitation> invitations = Stream.concat(
                        invitationRepository.findWaitingFor(userId).stream()
                                .map(invitation -> invitation(invitation, invitation.getInviterId(), "INVITED_ME")),
                        invitationRepository.findSentBy(userId).stream()
                                .map(invitation -> invitation(invitation, invitation.getInviteeId(), "INVITED_BY_ME")))
                .toList();
        return new PersonalDataSection("groupInvitations", invitations);
    }

    private static Invitation invitation(MemberInvitation invitation, UUID otherId, String direction) {
        return new Invitation(invitation.getGroup().getId(), invitation.getGroup().getName(), otherId, direction,
                invitation.getCreatedAt());
    }

    private record Invitation(UUID groupId, String groupName, UUID userId, String direction,
                              OffsetDateTime invitedAt) {
    }
}
