package com.typer.friends.internal.domain;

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
@Table(name = "friend_links")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FriendLink {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private String code;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public static FriendLink issue(UUID userId, OffsetDateTime now) {
        FriendLink link = new FriendLink();
        link.userId = userId;
        link.code = FriendCode.generate();
        link.createdAt = now;
        return link;
    }

    public String rotate(OffsetDateTime now) {
        code = FriendCode.generate();
        createdAt = now;
        return code;
    }
}
