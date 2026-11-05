package com.fiply.users.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Accounts in numbers. Days are counted in the site's display zone.")
public record AdminUserStats(
        @Schema(description = "Accounts that are not deleted") long accounts,
        @Schema(description = "Accounts still carrying the name they got at sign-up") long withoutNickname,
        long suspended,
        long deleted,
        long admins,
        long signedUpToday,
        long signedUpLast7Days,
        long signedUpLast30Days,
        @Schema(description = "Sign-ups per day over the last 30 days, oldest first, days without one included")
        List<SignUpDay> signUpsPerDay
) {

    @Schema(name = "AdminSignUpDay")
    public record SignUpDay(LocalDate day, long accounts) {
    }
}
