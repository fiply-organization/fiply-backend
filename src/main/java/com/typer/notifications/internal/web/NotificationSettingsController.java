package com.typer.notifications.internal.web;

import com.typer.notifications.internal.DeviceRegistrationService;
import com.typer.notifications.internal.NotificationSettingsView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Notification settings", description = "Which push notifications the signed-in player wants.")
@RestController
@RequestMapping("/api/me/notification-settings")
@RequiredArgsConstructor
class NotificationSettingsController {

    private final DeviceRegistrationService registrationService;

    @Operation(summary = "Which push notifications I want",
            description = "Everything is on until the player turns something off, so a fresh account needs "
                    + "no call here at all.")
    @GetMapping
    NotificationSettingsView settings() {
        return registrationService.settings();
    }

    @Operation(summary = "Choose which push notifications to get",
            description = "Goals fire on every goal of a match the player bet on, which is the chatty one; "
                    + "results fire once per match, when it is settled. Turning both off silences push "
                    + "without unregistering the device.")
    @PutMapping
    NotificationSettingsView changeSettings(@RequestBody NotificationSettingsRequest request) {
        return registrationService.changeSettings(request.matchGoals(), request.matchResults());
    }
}
