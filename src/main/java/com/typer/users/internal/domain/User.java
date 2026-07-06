package com.typer.users.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "external_id", nullable = false, updatable = false)
    private String externalId;

    @Column(nullable = false)
    private String login;

    @Column(nullable = false)
    private String email;

    @Column(name = "avatar_url")
    private String avatarUrl;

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

    private User(UUID id, String externalId, String login, String email) {
        this.id = id;
        this.externalId = externalId;
        this.login = login;
        this.email = email;
        this.role = UserGlobalRole.USER;
        this.status = UserStatus.ACTIVE;
        this.points = 0;
    }

    public static User provision(String externalId, String login, String email) {
        return new User(UUID.randomUUID(), externalId, login, email);
    }

    public void applyPoints(int totalPoints, OffsetDateTime calculatedAt) {
        this.points = totalPoints;
        this.pointsCalculatedAt = calculatedAt;
    }
}
