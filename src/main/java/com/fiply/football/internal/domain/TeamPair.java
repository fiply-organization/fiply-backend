package com.fiply.football.internal.domain;

public record TeamPair(long lowApiId, long highApiId) {

    public TeamPair {
        if (lowApiId >= highApiId) {
            throw new IllegalArgumentException("A team pair needs two different teams in ascending order");
        }
    }

    public static TeamPair of(long oneApiId, long otherApiId) {
        return new TeamPair(Math.min(oneApiId, otherApiId), Math.max(oneApiId, otherApiId));
    }

    public String providerKey() {
        return lowApiId + "-" + highApiId;
    }
}
