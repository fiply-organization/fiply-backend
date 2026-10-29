package com.fiply.moderation.internal.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PlayerReportRepository extends JpaRepository<PlayerReport, UUID> {

    @Modifying
    @Query(value = """
            insert into player_reports (id, reporter_id, reported_id, reason, reported_at)
            values (:id, :reporterId, :reportedId, :reason, :reportedAt)
            on conflict (reporter_id, reported_id, reason)
            do update set reported_at = excluded.reported_at
            """, nativeQuery = true)
    void upsert(@Param("id") UUID id,
                @Param("reporterId") UUID reporterId,
                @Param("reportedId") UUID reportedId,
                @Param("reason") String reason,
                @Param("reportedAt") OffsetDateTime reportedAt);

    List<PlayerReport> findByReporterIdOrderByReportedAtDesc(UUID reporterId);

    List<PlayerReport> findAllByOrderByReportedAtDescIdDesc(Limit limit);

    @Query("""
            select new com.fiply.moderation.internal.domain.ReportCount(r.reportedId, count(distinct r.reporterId))
            from PlayerReport r
            where r.reportedId in :reportedIds
            group by r.reportedId
            """)
    List<ReportCount> countByReported(@Param("reportedIds") Collection<UUID> reportedIds);

    @Modifying
    @Query("delete from PlayerReport r where r.reporterId = :userId or r.reportedId = :userId")
    int deleteInvolving(@Param("userId") UUID userId);
}
