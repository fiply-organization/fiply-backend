package com.fiply.users.internal;

import java.util.List;
import java.util.Optional;

public final class AvatarCatalog {

    private static final String PATH = "/avatars/%s.svg";

    private static final List<String> IDS = List.of(
            "striker", "keeper", "referee", "captain", "rocket", "lion",
            "fox", "owl", "shark", "dragon", "comet", "anchor");

    private AvatarCatalog() {
    }

    public static List<Avatar> all() {
        return IDS.stream().map(id -> new Avatar(id, PATH.formatted(id))).toList();
    }

    public static Optional<String> urlOf(String avatarId) {
        return IDS.contains(avatarId) ? Optional.of(PATH.formatted(avatarId)) : Optional.empty();
    }

    public record Avatar(String id, String url) {
    }
}
