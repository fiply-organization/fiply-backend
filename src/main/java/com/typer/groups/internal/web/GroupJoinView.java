package com.typer.groups.internal.web;

import com.typer.groups.internal.GroupDetail;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The group a code let the caller into.")
record GroupJoinView(
        @Schema(description = "True when the caller was already a member, so nothing changed and the app can "
                + "say so instead of welcoming them again")
        boolean alreadyMember,
        GroupDetail group
) {
}
