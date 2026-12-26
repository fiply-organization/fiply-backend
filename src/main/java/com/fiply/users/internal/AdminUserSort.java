package com.fiply.users.internal;

import org.springframework.data.domain.Sort;

public enum AdminUserSort {
    CREATED("u.created_at", Sort.Direction.DESC),
    LAST_SEEN("u.last_seen_at", Sort.Direction.DESC),
    POINTS("u.points", Sort.Direction.DESC),
    NAME("lower(u.login)", Sort.Direction.ASC);

    private final String column;
    private final Sort.Direction usual;

    AdminUserSort(String column, Sort.Direction usual) {
        this.column = column;
        this.usual = usual;
    }

    String orderBy(Sort.Direction direction) {
        return column + " " + (direction == null ? usual : direction).name() + " nulls last, u.id";
    }
}
