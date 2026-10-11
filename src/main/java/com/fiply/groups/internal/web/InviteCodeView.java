package com.fiply.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A group's current invite code.")
record InviteCodeView(@Schema(description = "Eight characters with no separator, from an alphabet without "
        + "look-alikes (no 0, O, 1, I or L)", example = "7X3K9QMF") String inviteCode) {
}
