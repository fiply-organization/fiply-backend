package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "How far the accounts created in a range got: first prediction, group, invitation.")
public record AdminActivationFunnel(
        @Schema(description = "First day of the range") LocalDate from,
        @Schema(description = "Last day of the range, today at the latest") LocalDate to,
        @Schema(description = "Accounts created in the range, without deleted and demo ones; the top of the funnel")
        long accounts,
        @Schema(description = "When the first inviter was recorded: invitations before it are unknown, not zero. "
                + "Null until somebody invites") @Nullable OffsetDateTime invitesCountedFrom,
        @Schema(description = "PREDICTED, JOINED_GROUP and INVITED, in that order") List<StepRow> steps
) {

    @Schema(name = "AdminActivationStep")
    public enum Step {
        PREDICTED,
        JOINED_GROUP,
        INVITED
    }

    @Schema(name = "AdminActivationStepRow")
    public record StepRow(
            Step step,
            @Schema(description = "Of the accounts, the ones that did this step and every step before it; "
                    + "draw the funnel from this") long reached,
            @Schema(description = "Of the accounts, the ones that did this step, whatever they did with the others")
            long players
    ) {
    }
}
