package com.typer.users;

import java.util.UUID;

public record UserView(UUID id, String externalId, String login) {
}
