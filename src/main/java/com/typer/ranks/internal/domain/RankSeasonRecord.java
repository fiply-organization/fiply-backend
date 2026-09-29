package com.typer.ranks.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "rank_seasons")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankSeasonRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private String sport;

    @Column(name = "season_key", nullable = false, updatable = false)
    private String seasonKey;

    @Column(name = "starts_on", nullable = false)
    private LocalDate startsOn;

    @Column(name = "ends_on", nullable = false)
    private LocalDate endsOn;

    @Column(name = "frozen_at")
    private OffsetDateTime frozenAt;

    public static RankSeasonRecord open(String sport, String seasonKey, LocalDate startsOn, LocalDate endsOn) {
        RankSeasonRecord season = new RankSeasonRecord();
        season.sport = sport;
        season.seasonKey = seasonKey;
        season.startsOn = startsOn;
        season.endsOn = endsOn;
        return season;
    }

    public boolean isFrozen() {
        return frozenAt != null;
    }

    public void reschedule(LocalDate startsOn, LocalDate endsOn) {
        if (frozenAt == null) {
            this.startsOn = startsOn;
            this.endsOn = endsOn;
        }
    }

    public void freeze(OffsetDateTime now) {
        if (frozenAt == null) {
            frozenAt = now;
        }
    }
}
