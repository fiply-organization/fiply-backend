package com.typer.notifications.internal.web;

import com.typer.notifications.DevicePlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "A device that should receive push notifications for the signed-in player.")
record RegisterDeviceRequest(
        @NotBlank(message = "token is required")
        @Size(max = 512, message = "token is at most 512 characters")
        @Schema(description = "Provider registration token from the mobile SDK") String token,
        @NotNull(message = "platform is required") DevicePlatform platform
) {
}
