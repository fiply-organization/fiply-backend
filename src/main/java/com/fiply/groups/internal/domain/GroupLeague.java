package com.fiply.groups.internal.domain;

import com.fiply.shared.game.CompetitionSeason;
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
@Table(name = "group_leagues")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupLeague {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id", nullable = false)
    private Group group;

    @Column(name = "league_api_id", nullable = false)
    private long leagueApiId;

    @Column(name = "season_year", nullable = false)
    private int seasonYear;

    @Column(name = "counted_from", nullable = false, updatable = false)
    private OffsetDateTime countedFrom;

    @Column(name = "finished_at")
    private OffsetDateTime finishedAt;

    public static GroupLeague track(Group group, CompetitionSeason season, OffsetDateTime now) {
        GroupLeague tracked = new GroupLeague();
        tracked.group = group;
        tracked.leagueApiId = season.leagueApiId();
        tracked.seasonYear = season.seasonYear();
        tracked.countedFrom = now;
        return tracked;
    }

    public CompetitionSeason season() {
        return new CompetitionSeason(leagueApiId, seasonYear);
    }

    public boolean isFinished() {
        return finishedAt != null;
    }

    public void finish(OffsetDateTime now) {
        if (finishedAt == null) {
            finishedAt = now;
        }
    }
}
