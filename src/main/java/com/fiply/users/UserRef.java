package com.fiply.users;

import java.util.UUID;

public record UserRef(UUID id, String login, Avatar avatar) {
}
