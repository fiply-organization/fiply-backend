package com.fiply.football.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "clean_sheet_backlog")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CleanSheetBacklogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "season_id", nullable = false, updatable = false)
    private Season season;

    @Column(name = "fixture_api_id", nullable = false, updatable = false)
    private Long fixtureApiId;

    @Column(name = "home_team_api_id", nullable = false, updatable = false)
    private Long homeTeamApiId;

    @Column(name = "away_team_api_id", nullable = false, updatable = false)
    private Long awayTeamApiId;

    @Column(name = "home_goals", nullable = false, updatable = false)
    private Integer homeGoals;

    @Column(name = "away_goals", nullable = false, updatable = false)
    private Integer awayGoals;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private boolean skipped;

    @Column(name = "counted_at")
    private OffsetDateTime countedAt;

    public static CleanSheetBacklogEntry of(Season season, long fixtureApiId, long homeTeamApiId, long awayTeamApiId,
                                            int homeGoals, int awayGoals) {
        CleanSheetBacklogEntry entry = new CleanSheetBacklogEntry();
        entry.season = season;
        entry.fixtureApiId = fixtureApiId;
        entry.homeTeamApiId = homeTeamApiId;
        entry.awayTeamApiId = awayTeamApiId;
        entry.homeGoals = homeGoals;
        entry.awayGoals = awayGoals;
        return entry;
    }

    public Integer concededBy(long teamApiId) {
        if (teamApiId == homeTeamApiId) {
            return awayGoals;
        }
        if (teamApiId == awayTeamApiId) {
            return homeGoals;
        }
        return null;
    }

    public void markCounted(OffsetDateTime at) {
        this.countedAt = at;
    }

    public boolean failedAttempt(int maxAttempts, OffsetDateTime at) {
        attempts++;
        if (attempts < maxAttempts) {
            return false;
        }
        skipped = true;
        countedAt = at;
        return true;
    }
}
