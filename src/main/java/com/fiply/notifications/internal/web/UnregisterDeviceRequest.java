package com.fiply.notifications.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "The registration token to forget.")
record UnregisterDeviceRequest(
        @NotBlank(message = "token is required")
        String token
) {
}
