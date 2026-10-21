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
@Table(name = "team_form_syncs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeamFormSync {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "team_api_id", nullable = false, updatable = false)
    private Long teamApiId;

    @Column(name = "synced_at", nullable = false)
    private OffsetDateTime syncedAt;

    public static TeamFormSync of(long teamApiId, OffsetDateTime syncedAt) {
        TeamFormSync sync = new TeamFormSync();
        sync.teamApiId = teamApiId;
        sync.syncedAt = syncedAt;
        return sync;
    }

    public void markSynced(OffsetDateTime at) {
        this.syncedAt = at;
    }
}
