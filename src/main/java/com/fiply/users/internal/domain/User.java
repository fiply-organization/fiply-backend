package com.fiply.users.internal.domain;

import com.fiply.users.Avatar;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "users")
@DynamicUpdate
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false)
    private String login;

    @Column(name = "login_generated", nullable = false)
    private boolean loginGenerated;

    @Column(name = "login_changed_at")
    private OffsetDateTime loginChangedAt;

    @Column(nullable = false)
    private String email;

    @Embedded
    private Avatar avatar;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Language language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserGlobalRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status;

    @Column(nullable = false)
    private int points;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "points_calculated_at")
    private OffsetDateTime pointsCalculatedAt;

    @Column(name = "suspended_at")
    private OffsetDateTime suspendedAt;

    @Column(name = "suspended_until")
    private OffsetDateTime suspendedUntil;

    @Column(name = "suspension_reason")
    private String suspensionReason;

    @Column(nullable = false)
    private boolean demo;

    @Enumerated(EnumType.STRING)
    @Column(name = "signup_client", insertable = false, updatable = false)
    private ClientKind signupClient;

    @Column(name = "last_seen_at", insertable = false, updatable = false)
    private OffsetDateTime lastSeenAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_seen_client", insertable = false, updatable = false)
    private ClientKind lastSeenClient;

    private User(UUID id, String login, String email, Language language) {
        this.id = id;
        this.login = login;
        this.loginGenerated = true;
        this.email = email;
        this.role = UserGlobalRole.USER;
        this.status = UserStatus.ACTIVE;
        this.points = 0;
        this.language = language;
    }

    public static User provision(String login, String email, Language language) {
        return new User(UUID.randomUUID(), login, email, language);
    }

    public void changeLogin(String login, OffsetDateTime changedAt, Duration onboardingWindow) {
        if (!loginGenerated && !isOnboarding(onboardingWindow, changedAt)) {
            this.loginChangedAt = changedAt;
        }
        this.login = login;
        this.loginGenerated = false;
    }

    public void renameByAdmin(String login) {
        this.login = login;
    }

    public OffsetDateTime loginChangeableFrom(Duration interval, OffsetDateTime now) {
        if (loginChangedAt == null) {
            return null;
        }
        OffsetDateTime from = loginChangedAt.plus(interval);
        return now.isBefore(from) ? from : null;
    }

    private boolean isOnboarding(Duration window, OffsetDateTime now) {
        return avatar == null && createdAt != null && now.isBefore(createdAt.plus(window));
    }

    public void changeAvatar(Avatar avatar) {
        this.avatar = avatar;
    }

    public void changeLanguage(Language language) {
        this.language = language;
    }

    public void changeEmail(String email) {
        this.email = email;
    }

    public void anonymize() {
        String marker = id.toString().replace("-", "").substring(0, 12);
        this.login = "deleted_" + marker;
        this.email = "deleted+" + marker + "@invalid";
        this.avatar = null;
        this.status = UserStatus.DELETED;
    }

    public boolean isDeleted() {
        return status == UserStatus.DELETED;
    }

    public boolean isAdmin() {
        return role == UserGlobalRole.ADMIN;
    }

    public void changeRole(UserGlobalRole role) {
        this.role = role;
    }

    public boolean isSuspended() {
        return status == UserStatus.SUSPENDED;
    }

    public void suspend(String reason, OffsetDateTime now, OffsetDateTime until) {
        if (!isSuspended()) {
            this.suspendedAt = now;
        }
        this.status = UserStatus.SUSPENDED;
        this.suspensionReason = reason;
        this.suspendedUntil = until;
    }

    public void reinstate() {
        this.status = UserStatus.ACTIVE;
        this.suspendedAt = null;
        this.suspensionReason = null;
        this.suspendedUntil = null;
    }
}
