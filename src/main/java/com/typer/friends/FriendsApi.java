package com.typer.friends;

import java.util.Set;
import java.util.UUID;

public interface FriendsApi {

    Set<UUID> friendsOf(UUID userId);
}
