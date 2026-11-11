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

    @Column(name = "push_texts", nullable = false)
    private int pushTexts;

    public static DeviceToken register(UUID userId, String token, DevicePlatform platform, int pushTexts,
                                       OffsetDateTime now) {
        DeviceToken device = new DeviceToken();
        device.userId = userId;
        device.token = token;
        device.platform = platform;
        device.pushTexts = pushTexts;
        device.createdAt = now;
        device.lastSeenAt = now;
        return device;
    }

    public void seenBy(UUID userId, DevicePlatform platform, int pushTexts, OffsetDateTime now) {
        this.userId = userId;
        this.platform = platform;
        this.pushTexts = pushTexts;
        this.lastSeenAt = now;
    }
}
