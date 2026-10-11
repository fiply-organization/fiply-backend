package com.fiply.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface PointRulesetRepository extends JpaRepository<PointRuleset, UUID> {

    @Query("select r from PointRuleset r where r.isDefault = true")
    Optional<PointRuleset> findDefault();
}
