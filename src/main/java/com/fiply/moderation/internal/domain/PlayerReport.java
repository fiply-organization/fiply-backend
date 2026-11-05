package com.fiply.moderation.internal.domain;

import com.fiply.moderation.internal.ReportReason;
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
@Table(name = "player_reports")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerReport {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "reporter_id", nullable = false, updatable = false)
    private UUID reporterId;

    @Column(name = "reported_id", nullable = false, updatable = false)
    private UUID reportedId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportReason reason;

    @Column(name = "reported_at", nullable = false)
    private OffsetDateTime reportedAt;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolution_note")
    private String resolutionNote;

    public void resolve(UUID adminId, String note, OffsetDateTime now) {
        this.resolvedAt = now;
        this.resolvedBy = adminId;
        this.resolutionNote = note;
    }

    public void reopen() {
        this.resolvedAt = null;
        this.resolvedBy = null;
        this.resolutionNote = null;
    }
}
