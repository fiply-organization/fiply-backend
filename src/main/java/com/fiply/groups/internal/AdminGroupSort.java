package com.fiply.groups.internal;

import org.springframework.data.domain.Sort;

public enum AdminGroupSort {
    CREATED("created_at", Sort.Direction.DESC),
    MEMBERS("member_count", Sort.Direction.DESC),
    NAME("lower(name)", Sort.Direction.ASC);

    private final String column;
    private final Sort.Direction usual;

    AdminGroupSort(String column, Sort.Direction usual) {
        this.column = column;
        this.usual = usual;
    }

    String orderBy(Sort.Direction direction) {
        return column + " " + (direction == null ? usual : direction).name() + ", id";
    }
}
