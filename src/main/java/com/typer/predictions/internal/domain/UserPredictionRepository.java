package com.typer.predictions.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface UserPredictionRepository extends JpaRepository<UserPrediction, UUID> {

    List<UserPrediction> findByUserIdAndFixtureApiId(UUID userId, long fixtureApiId);

    List<UserPrediction> findByUserIdAndFixtureApiIdIn(UUID userId, Collection<Long> fixtureApiIds);

    List<UserPrediction> findByFixtureApiId(long fixtureApiId);

    @Query("select coalesce(sum(p.globalPoints), 0) from UserPrediction p where p.userId = :userId")
    int sumGlobalPointsByUserId(@Param("userId") UUID userId);
}
