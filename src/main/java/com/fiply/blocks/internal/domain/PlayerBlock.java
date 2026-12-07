package com.fiply.blocks.internal.domain;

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
@Table(name = "player_blocks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerBlock {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "blocker_id", nullable = false, updatable = false)
    private UUID blockerId;

    @Column(name = "blocked_id", nullable = false, updatable = false)
    private UUID blockedId;

    @Column(name = "blocked_at", nullable = false, updatable = false)
    private OffsetDateTime blockedAt;
}
