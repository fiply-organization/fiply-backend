package com.typer.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A group's current invite code.")
record InviteCodeView(@Schema(example = "7X3K9QMF") String inviteCode) {
}
