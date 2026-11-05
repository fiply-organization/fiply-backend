package com.fiply.users.internal.domain;

import com.fiply.users.internal.identity.EmailCodePurpose;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private EmailCodePurpose purpose;

    @Column(name = "user_id", updatable = false)
    private UUID userId;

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

    private EmailLoginCode(UUID id, String email, EmailCodePurpose purpose, UUID userId, String codeHash,
                           OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        this.id = id;
        this.email = email;
        this.purpose = purpose;
        this.userId = userId;
        this.codeHash = codeHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.attempts = 0;
    }

    public static EmailLoginCode issueForLogin(String email, String codeHash,
                                               OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        return new EmailLoginCode(UUID.randomUUID(), email, EmailCodePurpose.LOGIN, null,
                codeHash, createdAt, expiresAt);
    }

    public static EmailLoginCode issueForEmailChange(String email, UUID userId, String codeHash,
                                                     OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        return new EmailLoginCode(UUID.randomUUID(), email, EmailCodePurpose.EMAIL_CHANGE, userId,
                codeHash, createdAt, expiresAt);
    }

    public static EmailLoginCode issueForCurrentEmailCheck(String email, UUID userId, String codeHash,
                                                           OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        return new EmailLoginCode(UUID.randomUUID(), email, EmailCodePurpose.EMAIL_CHANGE_CURRENT, userId,
                codeHash, createdAt, expiresAt);
    }

    public static EmailLoginCode issueForAdminRole(String email, UUID userId, String codeHash,
                                                   OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        return new EmailLoginCode(UUID.randomUUID(), email, EmailCodePurpose.ADMIN_ROLE, userId,
                codeHash, createdAt, expiresAt);
    }

    public boolean isUsable(OffsetDateTime now, int maxAttempts) {
        return consumedAt == null && expiresAt.isAfter(now) && attempts < maxAttempts;
    }

    public boolean isExpired(OffsetDateTime now) {
        return consumedAt == null && !expiresAt.isAfter(now);
    }

    public boolean belongsTo(UUID candidateUserId) {
        return userId != null && userId.equals(candidateUserId);
    }

    public boolean matches(String candidateCodeHash) {
        return codeHash.equals(candidateCodeHash);
    }

    public void consume(OffsetDateTime at) {
        this.consumedAt = at;
    }
}
