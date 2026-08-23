package com.typer.football.internal.domain;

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

    public void updateFromApi(LocalDate startDate, LocalDate endDate, boolean current) {
        this.startDate = startDate;
        this.endDate = endDate;
        this.current = current;
    }
}
