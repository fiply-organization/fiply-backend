package com.fiply.football.internal.sync;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

public enum SyncJob {

    REFERENCE("reference", "football.reference", Duration.ofHours(1), false,
            "Competitions, seasons, teams and the squads of teams with a match still to play"),
    SEASON_SCHEDULE("season-schedule", "football.season-schedule", Duration.ofHours(1), false,
            "The whole fixture list of every current season that is not over"),
    PLAYER_STATISTICS("player-statistics", "football.player-statistics", Duration.ofHours(1), false,
            "Season statistics of every player, goals and assists included, skipping seasons already over and stored"),
    PREVIOUS_SEASONS("previous-seasons", "football.previous-seasons", Duration.ofHours(1), false,
            "Last season of every competition: its teams, and its matches queued for clean sheets"),
    FIXTURE_WINDOW("fixture-window", "football.fixture-window", Duration.ofMinutes(10), false,
            "Fixtures from a day back to a week ahead"),
    STANDINGS("standings", "football.standings", Duration.ofMinutes(10), false,
            "League tables a finished match may have moved, and every table once a day"),
    LINEUPS("lineups", "football.lineups", Duration.ofMinutes(10), false,
            "Line-ups of upcoming and live matches"),
    LINEUP_BACKFILL("lineup-backfill", "football.lineup-backfill", Duration.ofMinutes(10), false,
            "Line-ups of recently finished matches that never got one"),
    FIXTURE_STATISTICS("fixture-statistics", "football.fixture-statistics", Duration.ofMinutes(10), false,
            "Team statistics of matches just finished, fetched again an hour later"),
    FIXTURE_PREDICTIONS("fixture-predictions", "football.fixture-predictions", Duration.ofMinutes(10), false,
            "The provider's predictions for matches of the next 7 days, refreshed every 12 hours"),
    HEAD_TO_HEAD("head-to-head", "football.head-to-head", Duration.ofMinutes(10), false,
            "Past meetings of the teams playing in the next 7 days, refreshed weekly"),
    TEAM_FORM("team-form", "football.team-form", Duration.ofMinutes(10), false,
            "Latest matches from the provider for teams playing in the next 7 days whose own matches we lack, refreshed daily"),
    STALE_SWEEP("stale-sweep", "football.stale-sweep", Duration.ofMinutes(10), false,
            "Matches still unsettled past the live poll window"),
    RESULT_BACKFILL("result-backfill", "football.result-backfill", Duration.ofHours(1), true,
            "Finished matches whose result was never announced"),
    MATCH_DETAILS_BACKFILL("match-details-backfill", "football.match-details-backfill", Duration.ofHours(1), true,
            "Statistics and line-ups of finished matches that have none"),
    KIT_BACKFILL("kit-backfill", "football.kit-backfill", Duration.ofHours(1), true,
            "Kit colours of line-ups saved before colours were kept"),
    CLEAN_SHEET_BACKFILL("clean-sheet-backfill", "football.clean-sheet-backfill", Duration.ofHours(1), true,
            "Clean sheets of last season's goalkeepers and defenders"),
    MEDIA_MIRROR("media-mirror", "football.media-mirror", Duration.ofHours(1), false,
            "Copies of the club crests, competition logos and country flags not stored on our server yet");

    private final String key;
    private final String lockName;
    private final Duration lockAtMostFor;
    private final boolean backfill;
    private final String description;

    SyncJob(String key, String lockName, Duration lockAtMostFor, boolean backfill, String description) {
        this.key = key;
        this.lockName = lockName;
        this.lockAtMostFor = lockAtMostFor;
        this.backfill = backfill;
        this.description = description;
    }

    public static Optional<SyncJob> byKey(String key) {
        return Arrays.stream(values()).filter(job -> job.key.equals(key)).findFirst();
    }

    public String key() {
        return key;
    }

    public String lockName() {
        return lockName;
    }

    public Duration lockAtMostFor() {
        return lockAtMostFor;
    }

    public boolean backfill() {
        return backfill;
    }

    public String description() {
        return description;
    }
}
