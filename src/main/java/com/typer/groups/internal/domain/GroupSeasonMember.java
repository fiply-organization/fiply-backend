package com.typer.groups.internal.domain;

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

import java.util.UUID;

@Entity
@Table(name = "group_season_members")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupSeasonMember {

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

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    public static GroupSeasonMember of(GroupLeague season, UUID userId) {
        GroupSeasonMember member = new GroupSeasonMember();
        member.group = season.getGroup();
        member.leagueApiId = season.getLeagueApiId();
        member.seasonYear = season.getSeasonYear();
        member.userId = userId;
        return member;
    }
}
