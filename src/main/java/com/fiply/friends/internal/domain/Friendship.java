package com.fiply.friends.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "friendships")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Friendship {

    @Id
    private UUID id;

    @Column(name = "inviter_id", nullable = false, updatable = false)
    private UUID inviterId;

    @Column(name = "invitee_id", nullable = false, updatable = false)
    private UUID inviteeId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "accepted_at")
    private OffsetDateTime acceptedAt;

    public static Friendship invitation(UUID inviterId, UUID inviteeId, OffsetDateTime now) {
        Friendship friendship = new Friendship();
        friendship.id = UUID.randomUUID();
        friendship.inviterId = inviterId;
        friendship.inviteeId = inviteeId;
        friendship.createdAt = now;
        return friendship;
    }

    public static Friendship accepted(UUID inviterId, UUID inviteeId, OffsetDateTime now) {
        Friendship friendship = invitation(inviterId, inviteeId, now);
        friendship.acceptedAt = now;
        return friendship;
    }

    public void accept(OffsetDateTime now) {
        if (acceptedAt == null) {
            acceptedAt = now;
        }
    }

    public boolean isAccepted() {
        return acceptedAt != null;
    }

    public UUID otherThan(UUID userId) {
        return inviterId.equals(userId) ? inviteeId : inviterId;
    }
}
