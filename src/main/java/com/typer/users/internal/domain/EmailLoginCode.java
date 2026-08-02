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
@Table(name = "email_login_codes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailLoginCode {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private String email;

    @Column(name = "code_hash", nullable = false, updatable = false)
    private String codeHash;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "consumed_at")
    private OffsetDateTime consumedAt;

    private EmailLoginCode(UUID id, String email, String codeHash, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        this.id = id;
        this.email = email;
        this.codeHash = codeHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.attempts = 0;
    }

    public static EmailLoginCode issue(String email, String codeHash, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        return new EmailLoginCode(UUID.randomUUID(), email, codeHash, createdAt, expiresAt);
    }

    public boolean isUsable(OffsetDateTime now, int maxAttempts) {
        return consumedAt == null && expiresAt.isAfter(now) && attempts < maxAttempts;
    }

    public boolean matches(String candidateCodeHash) {
        return codeHash.equals(candidateCodeHash);
    }

    public void recordFailedAttempt() {
        this.attempts++;
    }

    public void consume(OffsetDateTime at) {
        this.consumedAt = at;
    }
}
