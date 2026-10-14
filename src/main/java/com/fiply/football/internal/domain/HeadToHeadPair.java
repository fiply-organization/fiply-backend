package com.fiply.football.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "head_to_head_pairs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HeadToHeadPair {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "team_low_api_id", nullable = false, updatable = false)
    private Long teamLowApiId;

    @Column(name = "team_high_api_id", nullable = false, updatable = false)
    private Long teamHighApiId;

    @Column(name = "synced_at", nullable = false)
    private OffsetDateTime syncedAt;

    public static HeadToHeadPair of(TeamPair teams, OffsetDateTime syncedAt) {
        HeadToHeadPair pair = new HeadToHeadPair();
        pair.teamLowApiId = teams.lowApiId();
        pair.teamHighApiId = teams.highApiId();
        pair.syncedAt = syncedAt;
        return pair;
    }

    public void markSynced(OffsetDateTime at) {
        this.syncedAt = at;
    }
}
