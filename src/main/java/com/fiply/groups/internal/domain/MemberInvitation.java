package com.fiply.groups.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "group_invitations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberInvitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id", nullable = false)
    private Group group;

    @Column(name = "invitee_id", nullable = false)
    private UUID inviteeId;

    @Column(name = "inviter_id", nullable = false)
    private UUID inviterId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public static MemberInvitation of(Group group, UUID inviteeId, UUID inviterId, OffsetDateTime createdAt) {
        MemberInvitation invitation = new MemberInvitation();
        invitation.group = group;
        invitation.inviteeId = inviteeId;
        invitation.inviterId = inviterId;
        invitation.createdAt = createdAt;
        return invitation;
    }
}
