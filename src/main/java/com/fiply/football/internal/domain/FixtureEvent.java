package com.fiply.football.internal.domain;

import com.fiply.football.MatchPeriod;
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

import java.util.Set;

@Entity
@Table(name = "fixture_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FixtureEvent {

    public static final String TYPE_GOAL = "Goal";
    public static final String TYPE_CARD = "Card";
    public static final String DETAIL_OWN_GOAL = "Own Goal";
    public static final String DETAIL_MISSED_PENALTY = "Missed Penalty";
    public static final Set<String> NON_SCORING_GOAL_DETAILS = Set.of(DETAIL_OWN_GOAL, DETAIL_MISSED_PENALTY);
    public static final String SHOOTOUT_COMMENT = "Penalty Shootout";
    private static final int HALF_LENGTH = 45;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fixture_id", nullable = false, updatable = false)
    private Fixture fixture;

    @Column(nullable = false)
    private Integer minute;

    @Column(name = "extra_minute")
    private Integer extraMinute;

    @Column(name = "team_api_id", nullable = false)
    private Long teamApiId;

    @Column(name = "player_api_id")
    private Long playerApiId;

    @Column(name = "player_name")
    private String playerName;

    @Column(name = "assist_player_api_id")
    private Long assistPlayerApiId;

    @Column(name = "assist_name")
    private String assistName;

    @Column(nullable = false)
    private String type;

    private String detail;

    private String comments;

    private FixtureEvent(Fixture fixture, Integer minute, Integer extraMinute, Long teamApiId,
                         Long playerApiId, String playerName, Long assistPlayerApiId, String assistName,
                         String type, String detail, String comments) {
        this.fixture = fixture;
        this.minute = minute;
        this.extraMinute = extraMinute;
        this.teamApiId = teamApiId;
        this.playerApiId = playerApiId;
        this.playerName = playerName;
        this.assistPlayerApiId = assistPlayerApiId;
        this.assistName = assistName;
        this.type = type;
        this.detail = detail;
        this.comments = comments;
    }

    public static FixtureEvent fromApi(Fixture fixture, Integer minute, Integer extraMinute, Long teamApiId,
                                       Long playerApiId, String playerName, Long assistPlayerApiId, String assistName,
                                       String type, String detail, String comments) {
        return new FixtureEvent(fixture, minute, extraMinute, teamApiId,
                playerApiId, playerName, assistPlayerApiId, assistName, type, detail, comments);
    }

    public boolean isScoringGoal() {
        return TYPE_GOAL.equals(type)
                && !isShootout()
                && (detail == null || !NON_SCORING_GOAL_DETAILS.contains(detail));
    }

    public boolean isOwnGoal() {
        return TYPE_GOAL.equals(type) && !isShootout() && DETAIL_OWN_GOAL.equals(detail);
    }

    public boolean hasAssist() {
        return assistPlayerApiId != null || (assistName != null && !assistName.isBlank());
    }

    public boolean isShootout() {
        return comments != null && comments.contains(SHOOTOUT_COMMENT);
    }

    public MatchPeriod period() {
        if (isShootout()) {
            return MatchPeriod.PENALTIES;
        }
        int played = minute == null ? 0 : minute;
        if (played <= HALF_LENGTH) {
            return MatchPeriod.FIRST_HALF;
        }
        return played <= 2 * HALF_LENGTH ? MatchPeriod.SECOND_HALF : MatchPeriod.EXTRA_TIME;
    }

    public boolean isCard() {
        return TYPE_CARD.equals(type);
    }
}
