package com.typer.users.internal.domain;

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
@Table(name = "magic_link_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MagicLinkToken {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private String email;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "consumed_at")
    private OffsetDateTime consumedAt;

    private MagicLinkToken(UUID id, String email, String tokenHash, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        this.id = id;
        this.email = email;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public static MagicLinkToken issue(String email, String tokenHash, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        return new MagicLinkToken(UUID.randomUUID(), email, tokenHash, createdAt, expiresAt);
    }

    public boolean isUsable(OffsetDateTime now) {
        return consumedAt == null && expiresAt.isAfter(now);
    }

    public void consume(OffsetDateTime at) {
        this.consumedAt = at;
    }
}
