package com.fiply.users.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "One page of accounts, newest first.")
public record AdminUserPage(
        @Schema(description = "How many accounts match, across every page") long total,
        List<AdminUserView> users
) {
}
