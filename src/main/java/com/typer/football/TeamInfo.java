package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A team: apiId, name and crest.")
public record TeamInfo(long apiId, String name, String logo) {
}
