package com.fiply.notifications.internal.web;

import com.fiply.notifications.internal.ConflictRetry;
import com.fiply.notifications.internal.DeviceRegistrationService;
import com.fiply.notifications.internal.NotificationSettingsView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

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
            description = "Kick-off fires once when a match the player bet on starts; "
                    + "goals fire on every goal of a match the player bet on, which is the chatty one; "
                    + "results fire once per match, when it is settled; friends fire when somebody invites the "
                    + "player or accepts their invitation; groups fire when somebody joins a group the player runs "
                    + "with its code. "
                    + "Turning them all off silences push without unregistering the device.")
    @ApiResponse(responseCode = "400", description = "A flag is missing")
    @PutMapping
    NotificationSettingsView changeSettings(@Valid @RequestBody NotificationSettingsRequest request) {
        return ConflictRetry.call(() -> registrationService.changeSettings(request.switches()));
    }

    @Operation(summary = "Silence push for a while",
            description = "Mutes every category at once and expires by itself, so nobody stays silent by "
                    + "accident. An absent \"minutes\" means indefinitely, until the player turns push back on.")
    @PutMapping("/mute")
    NotificationSettingsView mute(@Valid @RequestBody(required = false) MuteRequest request) {
        Integer minutes = request == null ? null : request.minutes();
        return ConflictRetry.call(() ->
                registrationService.mute(minutes == null ? null : Duration.ofMinutes(minutes)));
    }

    @Operation(summary = "Turn push back on",
            description = "Lifts the silence and leaves the category switches exactly as they were.")
    @DeleteMapping("/mute")
    NotificationSettingsView unmute() {
        return ConflictRetry.call(registrationService::unmute);
    }
}
