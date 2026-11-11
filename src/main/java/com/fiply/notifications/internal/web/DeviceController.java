package com.fiply.notifications.internal.web;

import com.fiply.notifications.internal.ConflictRetry;
import com.fiply.notifications.internal.DeviceRegistrationService;
import com.fiply.notifications.internal.MissingDeviceTokenException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Devices", description = "Push registration for the signed-in player.")
@RestController
@RequestMapping("/api/me/devices")
@RequiredArgsConstructor
class DeviceController {

    private final DeviceRegistrationService registrationService;

    @Operation(summary = "Register this device for push",
            description = "Idempotent: sending the same token again only refreshes when it was last seen, and "
                    + "moves it to the caller if somebody else was signed in on that device before.")
    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(@Valid @RequestBody RegisterDeviceRequest request) {
        ConflictRetry.run(() -> registrationService.register(request.token(), request.platform(),
                request.pushTexts()));
    }

    @Operation(summary = "Stop sending push to this device",
            description = "Call it on logout. A token belonging to somebody else is ignored rather than "
                    + "deleted, so one player cannot silence another player's phone. Send the token in the "
                    + "body: the query parameter still works for older clients but puts the token in every "
                    + "access log on the way, so it will be withdrawn.")
    @ApiResponse(responseCode = "400", description = "No token given in either the body or the query")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unregister(@Valid @RequestBody(required = false) UnregisterDeviceRequest request,
                    @Parameter(description = "Deprecated: send the token in the body instead")
                    @RequestParam(required = false) String token) {
        String given = request == null ? token : request.token();
        if (given == null || given.isBlank()) {
            throw new MissingDeviceTokenException();
        }
        registrationService.unregister(given);
    }
}
