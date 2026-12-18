package com.fiply.ranks.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "rank_elite_cuts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankEliteCut {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String sport;

    @Column(name = "season_key", nullable = false, updatable = false)
    private String seasonKey;

    @Column(nullable = false, updatable = false)
    private boolean elite;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private OffsetDateTime decidedAt;

    public static RankEliteCut of(UUID userId, String sport, String seasonKey, boolean elite,
                                  OffsetDateTime decidedAt) {
        RankEliteCut cut = new RankEliteCut();
        cut.userId = userId;
        cut.sport = sport;
        cut.seasonKey = seasonKey;
        cut.elite = elite;
        cut.decidedAt = decidedAt;
        return cut;
    }
}
