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

    public static GroupLeague track(Group group, long leagueApiId) {
        GroupLeague tracked = new GroupLeague();
        tracked.group = group;
        tracked.leagueApiId = leagueApiId;
        return tracked;
    }
}
