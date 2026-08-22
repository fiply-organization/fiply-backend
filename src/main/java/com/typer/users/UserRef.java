package com.typer.users;

import java.util.UUID;

public record UserRef(UUID id, String login, String avatarUrl) {
}
