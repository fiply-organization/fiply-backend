package com.fiply.users.internal;

import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.identity.Provider;
import io.swagger.v3.oas.annotations.media.Schema;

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
        @Schema(description = "When the account was suspended, null when it is not") OffsetDateTime suspendedAt,
        @Schema(description = "Why, as the admin wrote it; seen only in the back office") String suspensionReason,
        @Schema(description = "How the account signs in; filled only on the single-account read")
        List<Provider> providers
) {
}
