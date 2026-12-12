package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

@Schema(description = "The user's current bets for a fixture plus lock state and group context.")
public record MyPrediction(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "True once predictions can no longer be changed (kickoff passed or not upcoming)") boolean locked,
        @Schema(description = "Predicted exact score, null if not placed") @Nullable ExactScoreView exactScore,
        @Schema(description = "Predicted goalscorer apiId, null if not placed or when noScorer") @Nullable Long scorerPlayerId,
        @Schema(description = "Predicted assist apiId, null if not placed or when noAssist") @Nullable Long assistPlayerId,
        @Schema(description = "True when the scorer bet is \"no scorer\", which picks no player")
        boolean noScorer,
        @Schema(description = "True when the assist bet is \"no assist\", which picks no player")
        boolean noAssist,
        @Schema(description = "Predicted cards bucket, null if not placed") @Nullable CardsBucket cardsBucket,
        @Schema(description = "Groups this prediction counts in") List<GroupContextPort.GroupRef> groups,
        @Schema(description = "The picked goalscorer to print, null if not placed. Resolved from the player "
                + "himself, not from this match's squads, so a player who left the squad still has a name")
        @Nullable PickedPlayer scorer,
        @Schema(description = "The picked assister to print, null if not placed; same rules as scorer")
        @Nullable PickedPlayer assist,
        @Schema(description = "The same summary the day's list carries for this match")
        CompetitionFixture.Summary summary
) {

    @Schema(description = "Predicted exact score.")
    public record ExactScoreView(Integer home, Integer away) {
    }

    @Schema(description = "A picked player as he is printed.")
    public record PickedPlayer(
            @Schema(description = "Player apiId") long id,
            @Schema(description = "Null only when the player is unknown to us altogether") @Nullable String name,
            @Schema(description = "Always null for now: Fiply shows no photos of real people, for licensing reasons") @Nullable String photo,
            @Schema(description = "Shirt number at his club, as PlayerCandidate.shirtNumber; null when unknown")
            @Nullable Integer shirtNumber
    ) {
    }

    static MyPrediction from(long fixtureId,
                             boolean locked,
                             Map<BetType, UserPrediction> byType,
                             Map<Long, CompetitionPort.CandidateRef> players,
                             CompetitionFixture.Summary summary,
                             List<GroupContextPort.GroupRef> groups) {
        UserPrediction exact = byType.get(BetType.EXACT_SCORE);
        ExactScoreView exactScore = exact == null
                ? null
                : new ExactScoreView(exact.getPredictedHomeGoals(), exact.getPredictedAwayGoals());
        return new MyPrediction(
                fixtureId,
                locked,
                exactScore,
                playerId(byType.get(BetType.SCORER)),
                playerId(byType.get(BetType.ASSIST)),
                picksNobody(byType.get(BetType.SCORER)),
                picksNobody(byType.get(BetType.ASSIST)),
                cardsBucket(byType.get(BetType.CARDS)),
                groups,
                picked(playerId(byType.get(BetType.SCORER)), players),
                picked(playerId(byType.get(BetType.ASSIST)), players),
                summary
        );
    }

    private static PickedPlayer picked(Long playerApiId, Map<Long, CompetitionPort.CandidateRef> players) {
        if (playerApiId == null) {
            return null;
        }
        CompetitionPort.CandidateRef ref = players.get(playerApiId);
        return ref == null
                ? new PickedPlayer(playerApiId, null, null, null)
                : new PickedPlayer(playerApiId, ref.name(), ref.imageUrl(), ref.shirtNumber());
    }

    private static Long playerId(UserPrediction prediction) {
        return prediction == null ? null : prediction.getPredictedPlayerApiId();
    }

    private static boolean picksNobody(UserPrediction prediction) {
        return prediction != null && prediction.picksNobody();
    }

    private static CardsBucket cardsBucket(UserPrediction prediction) {
        return prediction == null ? null : prediction.getPredictedCardsBucket();
    }
}
