package com.fiply.notifications.internal.web;

import com.fiply.notifications.DevicePlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "A device that should receive push notifications for the signed-in player.")
record RegisterDeviceRequest(
        @NotBlank(message = "token is required")
        @Size(max = 512, message = "token is at most 512 characters")
        @Schema(description = "Provider registration token from the mobile SDK") String token,
        @NotNull(message = "platform is required") DevicePlatform platform,
        @Min(value = 1, message = "pushTexts is at least 1")
        @Schema(description = "Which set of push texts this build ships. Leave it out (or send 1) for the "
                + "original keys; 2 means the build also knows the push_v2_* keys with title arguments, and "
                + "this device then gets those instead; 3 means it also knows the rank and season keys "
                + "(push_v2_rank_*, push_v2_act_*, push_v2_season_ended_*), which go to nobody below 3; 4 means it "
                + "also knows push_v2_announcement_title and push_v2_announcement_body, each with one argument "
                + "that is the whole text, which carry the team's announcements and go to nobody below 4. Send it "
                + "on every registration, since it is overwritten each time", example = "4", nullable = true) Integer pushTexts
) {
}
