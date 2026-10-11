package com.fiply.notifications.internal.domain;

import com.fiply.notifications.DevicePlatform;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "device_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String token;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DevicePlatform platform;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "last_seen_at", nullable = false)
    private OffsetDateTime lastSeenAt;

    public static DeviceToken register(UUID userId, String token, DevicePlatform platform, OffsetDateTime now) {
        DeviceToken device = new DeviceToken();
        device.userId = userId;
        device.token = token;
        device.platform = platform;
        device.createdAt = now;
        device.lastSeenAt = now;
        return device;
    }

    public void seenBy(UUID userId, DevicePlatform platform, OffsetDateTime now) {
        this.userId = userId;
        this.platform = platform;
        this.lastSeenAt = now;
    }
}
