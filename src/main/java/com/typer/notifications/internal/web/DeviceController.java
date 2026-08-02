package com.typer.notifications.internal.web;

import com.typer.notifications.internal.DeviceRegistrationService;
import com.typer.notifications.internal.NotificationSettingsView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Devices", description = "Push registration for the signed-in player.")
@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
class DeviceController {

    private final DeviceRegistrationService registrationService;

    @Operation(summary = "Register this device for push",
            description = "Idempotent: sending the same token again only refreshes when it was last seen, and "
                    + "moves it to the caller if somebody else was signed in on that device before.")
    @PutMapping("/devices")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(@Valid @RequestBody RegisterDeviceRequest request) {
        registrationService.register(request.token(), request.platform());
    }

    @Operation(summary = "Stop sending push to this device",
            description = "Call it on logout. A token belonging to somebody else is ignored rather than "
                    + "deleted, so one player cannot silence another player's phone.")
    @DeleteMapping("/devices")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unregister(@Parameter(description = "The registration token to forget") @RequestParam String token) {
        registrationService.unregister(token);
    }

    @Operation(summary = "Which push notifications I want",
            description = "Everything is on until the player turns something off, so a fresh account needs "
                    + "no call here at all.")
    @GetMapping("/notification-settings")
    NotificationSettingsView settings() {
        return registrationService.settings();
    }

    @Operation(summary = "Choose which push notifications to get",
            description = "Goals fire on every goal of a match the player bet on, which is the chatty one; "
                    + "results fire once per match, when it is settled. Turning both off silences push "
                    + "without unregistering the device.")
    @PutMapping("/notification-settings")
    NotificationSettingsView changeSettings(@RequestBody NotificationSettingsRequest request) {
        return registrationService.changeSettings(request.matchGoals(), request.matchResults());
    }
}
