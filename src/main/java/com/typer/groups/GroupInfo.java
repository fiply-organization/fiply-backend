package com.typer.groups;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "A group the user belongs to.")
public record GroupInfo(UUID id, String name) {
}
