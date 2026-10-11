package com.fiply.football.internal.domain;

public record SeasonTableShape(Long seasonId, Long groupCount, Long relegationRows) {

    public boolean singleTable() {
        return groupCount <= 1;
    }

    public boolean relegationZone() {
        return relegationRows > 0;
    }
}
