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

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "seasons")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Season {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "league_id", nullable = false, updatable = false)
    private League league;

    @Column(nullable = false, updatable = false)
    private Integer year;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(nullable = false)
    private boolean current;

    @Column(name = "covers_lineups", nullable = false)
    private boolean coversLineups = true;

    @Column(name = "covers_fixture_statistics", nullable = false)
    private boolean coversFixtureStatistics = true;

    @Column(name = "covers_players", nullable = false)
    private boolean coversPlayers = true;

    @Column(name = "covers_standings", nullable = false)
    private boolean coversStandings = true;

    @Column(name = "covers_predictions", nullable = false)
    private boolean coversPredictions = true;

    @Column(name = "history_synced_at")
    private OffsetDateTime historySyncedAt;

    @Column(name = "clean_sheets_counted_at")
    private OffsetDateTime cleanSheetsCountedAt;

    private Season(League league, Integer year, LocalDate startDate, LocalDate endDate, boolean current) {
        this.league = league;
        this.year = year;
        this.startDate = startDate;
        this.endDate = endDate;
        this.current = current;
    }

    public static Season fromApi(League league, Integer year, LocalDate startDate, LocalDate endDate, boolean current) {
        return new Season(league, year, startDate, endDate, current);
    }

    public void markHistorySynced(OffsetDateTime at) {
        this.historySyncedAt = at;
    }

    public boolean isHistorySynced() {
        return historySyncedAt != null;
    }

    public void markCleanSheetsCounted(OffsetDateTime at) {
        this.cleanSheetsCountedAt = at;
    }

    public boolean isCleanSheetsCounted() {
        return cleanSheetsCountedAt != null;
    }

    public void updateFromApi(LocalDate startDate, LocalDate endDate, boolean current) {
        this.startDate = startDate;
        this.endDate = endDate;
        this.current = current;
    }

    public void updateCoverage(Boolean lineups, Boolean fixtureStatistics,
                               Boolean players, Boolean standings, Boolean predictions) {
        this.coversLineups = covered(lineups);
        this.coversFixtureStatistics = covered(fixtureStatistics);
        this.coversPlayers = covered(players);
        this.coversStandings = covered(standings);
        this.coversPredictions = covered(predictions);
    }

    private static boolean covered(Boolean declared) {
        return !Boolean.FALSE.equals(declared);
    }
}
