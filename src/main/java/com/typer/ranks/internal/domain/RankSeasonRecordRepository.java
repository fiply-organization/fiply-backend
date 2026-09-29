package com.typer.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface RankSeasonRecordRepository extends JpaRepository<RankSeasonRecord, Long> {

    @Modifying
    @Query(value = """
            insert into rank_seasons (sport, season_key, starts_on, ends_on)
            values (:sport, :seasonKey, :startsOn, :endsOn)
            on conflict (sport, season_key) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                       @Param("startsOn") LocalDate startsOn, @Param("endsOn") LocalDate endsOn);

    Optional<RankSeasonRecord> findBySportAndSeasonKey(String sport, String seasonKey);

    @Query("select s.seasonKey from RankSeasonRecord s where s.sport = :sport and s.frozenAt is not null")
    Set<String> findFrozenKeys(@Param("sport") String sport);

    List<RankSeasonRecord> findByFrozenAtIsNull();

    List<RankSeasonRecord> findBySportAndFrozenAtIsNotNullOrderByStartsOnDesc(String sport);
}
