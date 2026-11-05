package com.fiply.notifications.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "Push devices and deliveries in numbers.")
public record AdminPushStats(
        @Schema(description = "Registered devices, by platform") List<Devices> devices,
        @Schema(description = "Players with at least one registered device") long playersWithDevice,
        @Schema(description = "Messages handed to Firebase since this instance started, by platform and answer "
                + "(sent, unregistered, failed). Every deployment starts them from zero")
        List<Deliveries> deliveries,
        @Schema(description = "When this instance started counting") Instant countingSince
) {

    @Schema(name = "AdminPushDevices")
    public record Devices(String platform, long registered, @Schema(description = "Seen in the last 30 days")
                          long seenLast30Days) {
    }

    @Schema(name = "AdminPushDeliveries")
    public record Deliveries(String platform, String outcome, long messages) {
    }
}
