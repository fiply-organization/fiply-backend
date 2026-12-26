package com.fiply.groups.internal;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;

import java.util.UUID;

public record AdminGroupFilter(@Nullable String query, @Nullable UUID memberId, @Nullable Long leagueApiId,
                               @Nullable Integer minMembers, @Nullable Integer maxMembers, @Nullable Boolean playing,
                               AdminGroupSort sort, Sort.@Nullable Direction direction) {

    public static AdminGroupFilter matching(@Nullable String query, @Nullable UUID memberId) {
        return new AdminGroupFilter(query, memberId, null, null, null, null, AdminGroupSort.CREATED, null);
    }
}
