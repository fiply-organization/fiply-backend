package com.fiply.predictions.internal.web;

final class ZoneParameter {

    static final String DESCRIPTION = "IANA time zone of the player's phone, which decides where a calendar day "
            + "starts and ends. Leave it out to count days in the server's zone (Europe/Warsaw); an unknown zone "
            + "is a 400";
    static final String EXAMPLE = "Europe/Warsaw";

    private ZoneParameter() {
    }
}
