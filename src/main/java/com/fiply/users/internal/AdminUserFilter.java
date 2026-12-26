package com.fiply.users.internal;

import com.fiply.users.internal.domain.ClientKind;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserStatus;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;

public record AdminUserFilter(@Nullable String query, @Nullable UserStatus status, @Nullable UserGlobalRole role,
                              @Nullable ClientKind client, @Nullable Boolean named, AdminUserSort sort,
                              Sort.@Nullable Direction direction) {

    public static AdminUserFilter matching(@Nullable String query) {
        return new AdminUserFilter(query, null, null, null, null, AdminUserSort.CREATED, null);
    }
}
