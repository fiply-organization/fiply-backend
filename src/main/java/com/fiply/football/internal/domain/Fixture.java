package com.fiply.football.internal.domain;

import com.fiply.football.FixtureStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;

@Entity
@Table(name = "fixtures")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Fixture {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "api_id", nullable = false, updatable = false)
    private Long apiId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "season_id", nullable = false, updatable = false)
    private Season season;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "home_team_id", nullable = false, updatable = false)
    private Team homeTeam;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "away_team_id", nullable = false, updatable = false)
    private Team awayTeam;

    @Column(name = "kickoff_at", nullable = false)
    private OffsetDateTime kickoffAt;

    private String round;

    @Column(name = "api_status", nullable = false)
    private String apiStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FixtureStatus status;

    private Integer elapsed;

    @Column(name = "elapsed_extra")
    private Integer elapsedExtra;

    @Column(name = "goals_home")
    private Integer goalsHome;

    @Column(name = "goals_away")
    private Integer goalsAway;

    @Column(name = "fulltime_home")
    private Integer fulltimeHome;

    @Column(name = "fulltime_away")
    private Integer fulltimeAway;

    @Column(name = "penalty_home")
    private Integer penaltyHome;

    @Column(name = "penalty_away")
    private Integer penaltyAway;

    @Enumerated(EnumType.STRING)
    @Column(name = "winner_side", length = 4)
    private FixtureSide winnerSide;

    @Column(name = "result_signature")
    private String resultSignature;

    @Column(name = "finished_announced_at")
    private OffsetDateTime finishedAnnouncedAt;

    @Column(name = "details_backfilled_at")
    private OffsetDateTime detailsBackfilledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    private Fixture(Long apiId, Season season, Team homeTeam, Team awayTeam, OffsetDateTime kickoffAt, String round) {
        this.apiId = apiId;
        this.season = season;
        this.homeTeam = homeTeam;
        this.awayTeam = awayTeam;
        this.kickoffAt = kickoffAt;
        this.round = round;
        this.apiStatus = "NS";
        this.status = FixtureStatus.UPCOMING;
    }

    public static Fixture fromApi(Long apiId, Season season, Team homeTeam, Team awayTeam,
                                  OffsetDateTime kickoffAt, String round) {
        return new Fixture(apiId, season, homeTeam, awayTeam, kickoffAt, round);
    }

    public void recordAddedTime(Integer elapsedExtra) {
        this.elapsedExtra = elapsedExtra;
    }

    public void updateFromApi(OffsetDateTime kickoffAt, String round, String apiStatus, FixtureStatus status,
                              Integer elapsed, Integer goalsHome, Integer goalsAway,
                              Integer fulltimeHome, Integer fulltimeAway,
                              Integer penaltyHome, Integer penaltyAway, FixtureSide winnerSide) {
        this.kickoffAt = kickoffAt;
        this.round = round;
        this.apiStatus = apiStatus;
        this.status = status;
        this.elapsed = elapsed;
        this.goalsHome = goalsHome;
        this.goalsAway = goalsAway;
        this.fulltimeHome = fulltimeHome;
        this.fulltimeAway = fulltimeAway;
        this.penaltyHome = penaltyHome;
        this.penaltyAway = penaltyAway;
        this.winnerSide = winnerSide;
    }

    public Long winnerTeamApiId() {
        if (winnerSide == null) {
            return null;
        }
        return winnerSide == FixtureSide.HOME ? homeTeam.getApiId() : awayTeam.getApiId();
    }

    public Long loserTeamApiId() {
        if (winnerSide == null) {
            return null;
        }
        return winnerSide == FixtureSide.HOME ? awayTeam.getApiId() : homeTeam.getApiId();
    }

    public void announceFinished(String resultSignature, OffsetDateTime announcedAt) {
        this.resultSignature = resultSignature;
        this.finishedAnnouncedAt = announcedAt;
    }

    public void applyCorrectedSignature(String resultSignature) {
        this.resultSignature = resultSignature;
    }

    public boolean finishAnnounced() {
        return finishedAnnouncedAt != null;
    }

    public void stopWaitingForTheRestOfTheMatch() {
        this.status = FixtureStatus.CANCELLED;
    }
}
