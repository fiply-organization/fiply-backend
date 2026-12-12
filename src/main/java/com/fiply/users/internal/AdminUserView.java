package com.fiply.users.internal;

import com.fiply.users.internal.domain.ClientKind;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.identity.Provider;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "An account as the back office sees it, e-mail included.")
public record AdminUserView(
        UUID id,
        String login,
        @Schema(description = "False while the account still carries the name it was given at sign-up")
        boolean nicknameChosen,
        String email,
        UserGlobalRole role,
        UserStatus status,
        int points,
        OffsetDateTime createdAt,
        @Schema(description = "When the account was suspended, null when it is not") @Nullable OffsetDateTime suspendedAt,
        @Schema(description = "Why, as the admin wrote it; seen only in the back office") @Nullable String suspensionReason,
        @Schema(description = "When a time-limited suspension ends on its own; null for one that lasts until "
                + "reinstated, and when the account is not suspended") @Nullable OffsetDateTime suspendedUntil,
        @Schema(description = "How the account signs in; filled only on the single-account read")
        List<Provider> providers,
        @Schema(description = "What the player signed up from, told by the User-Agent; null for accounts older "
                + "than this field or never used after sign-up")
        @Nullable ClientKind signupClient,
        @Schema(description = "Last authenticated request, to within ten minutes; null when never seen since "
                + "the field exists")
        @Nullable OffsetDateTime lastSeenAt,
        @Schema(description = "What that last request came from") @Nullable ClientKind lastSeenClient,
        @Schema(description = "A made-up account of the store-review set, kept out of everybody else's sight")
        boolean demo
) {
}
