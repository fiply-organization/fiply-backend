package com.fiply.achievements.internal.web;

import com.fiply.achievements.internal.AdminBadgeTestPushService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminBadgeTestPushController {

    private final AdminBadgeTestPushService testPushService;

    @Operation(summary = "Send a player a sample push about an earned badge",
            description = "For checking the push on a phone, with the badge of the running month. No badge is "
                    + "awarded, so /api/me/badges stays as it was. It reaches only the player's devices whose build "
                    + "sends pushTexts 4 or more and only with badge notifications switched on.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @PostMapping("/api/admin/users/{userId}/test-pushes/badges")
    AdminBadgeTestPush send(@PathVariable UUID userId) {
        return new AdminBadgeTestPush(testPushService.send(userId));
    }

    @Schema(description = "The badge push handed over for delivery.")
    record AdminBadgeTestPush(
            @Schema(description = "The data.badgeKey of the push", example = "2027-01") String badgeKey
    ) {
    }
}
