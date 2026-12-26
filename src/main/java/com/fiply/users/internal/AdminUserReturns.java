package com.fiply.users.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "How many of the accounts created in a range came back later.")
public record AdminUserReturns(
        @Schema(description = "First day of the range") LocalDate from,
        @Schema(description = "Last day of the range, today at the latest") LocalDate to,
        @Schema(description = "One entry for 1, 7 and 30 days, in that order") List<After> after
) {

    @Schema(name = "AdminUserReturnsAfter")
    public record After(
            @Schema(description = "Days since the account was created", example = "7") int days,
            @Schema(description = "Accounts of the range at least that old, so they had the time to come back; "
                    + "the denominator") long accounts,
            @Schema(description = "Of those, the ones last seen that many days after sign-up or later") long returned
    ) {
    }
}
