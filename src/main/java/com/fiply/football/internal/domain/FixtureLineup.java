package com.fiply.football.internal.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "fixture_lineups")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FixtureLineup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fixture_id", nullable = false, updatable = false)
    private Fixture fixture;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    private String formation;

    @Column(name = "coach_api_id")
    private Long coachApiId;

    @Column(name = "coach_name")
    private String coachName;

    @Column(name = "coach_photo")
    private String coachPhoto;

    @Column(name = "outfield_shirt_color")
    private String outfieldShirtColor;

    @Column(name = "outfield_number_color")
    private String outfieldNumberColor;

    @Column(name = "outfield_border_color")
    private String outfieldBorderColor;

    @Column(name = "goalkeeper_shirt_color")
    private String goalkeeperShirtColor;

    @Column(name = "goalkeeper_number_color")
    private String goalkeeperNumberColor;

    @Column(name = "goalkeeper_border_color")
    private String goalkeeperBorderColor;

    @Column(name = "kit_checked_at")
    private OffsetDateTime kitCheckedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @OneToMany(mappedBy = "lineup", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<FixtureLineupPlayer> players = new ArrayList<>();

    private FixtureLineup(Fixture fixture, Team team) {
        this.fixture = fixture;
        this.team = team;
    }

    public static FixtureLineup fromApi(Fixture fixture, Team team) {
        return new FixtureLineup(fixture, team);
    }

    public void updateFromApi(String formation, Long coachApiId, String coachName, String coachPhoto) {
        this.formation = formation;
        this.coachApiId = coachApiId;
        this.coachName = coachName;
        this.coachPhoto = coachPhoto;
    }

    public void recordKit(KitColors outfield, KitColors goalkeeper, OffsetDateTime checkedAt) {
        this.outfieldShirtColor = outfield == null ? null : outfield.shirt();
        this.outfieldNumberColor = outfield == null ? null : outfield.number();
        this.outfieldBorderColor = outfield == null ? null : outfield.border();
        this.goalkeeperShirtColor = goalkeeper == null ? null : goalkeeper.shirt();
        this.goalkeeperNumberColor = goalkeeper == null ? null : goalkeeper.number();
        this.goalkeeperBorderColor = goalkeeper == null ? null : goalkeeper.border();
        this.kitCheckedAt = checkedAt;
    }

    public KitColors outfieldKit() {
        return outfieldShirtColor == null ? null
                : new KitColors(outfieldShirtColor, outfieldNumberColor, outfieldBorderColor);
    }

    public KitColors goalkeeperKit() {
        return goalkeeperShirtColor == null ? null
                : new KitColors(goalkeeperShirtColor, goalkeeperNumberColor, goalkeeperBorderColor);
    }

    public void clearPlayers() {
        players.clear();
    }

    public void addPlayers(List<FixtureLineupPlayer> additions) {
        players.addAll(additions);
    }
}
