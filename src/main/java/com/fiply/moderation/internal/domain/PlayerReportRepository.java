package com.fiply.moderation.internal.domain;

import com.fiply.moderation.internal.ReportReason;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlayerReportRepository extends JpaRepository<PlayerReport, UUID> {

    @Modifying
    @Query(value = """
            insert into player_reports (id, reporter_id, reported_id, reason, reported_at)
            values (:id, :reporterId, :reportedId, :reason, :reportedAt)
            on conflict (reporter_id, reported_id, reason)
            do update set reported_at = excluded.reported_at,
                          resolved_at = null,
                          resolved_by = null,
                          resolution_note = null
            """, nativeQuery = true)
    void upsert(@Param("id") UUID id,
                @Param("reporterId") UUID reporterId,
                @Param("reportedId") UUID reportedId,
                @Param("reason") String reason,
                @Param("reportedAt") OffsetDateTime reportedAt);

    List<PlayerReport> findByReporterIdOrderByReportedAtDesc(UUID reporterId);

    Optional<PlayerReport> findByReporterIdAndReportedIdAndReason(UUID reporterId, UUID reportedId,
                                                                  ReportReason reason);

    @Query("""
            select max(r.reportedAt) from PlayerReport r
            where r.reporterId = :reporterId and r.reportedAt >= :since and r.reportedId <> :reportedId
            group by r.reportedId
            order by max(r.reportedAt)
            """)
    List<OffsetDateTime> findOtherReportTimesSince(@Param("reporterId") UUID reporterId,
                                                   @Param("reportedId") UUID reportedId,
                                                   @Param("since") OffsetDateTime since);

    List<PlayerReport> findAllByOrderByReportedAtDescIdDesc(Limit limit);

    List<PlayerReport> findByResolvedAtIsNullOrderByReportedAtDescIdDesc(Limit limit);

    List<PlayerReport> findByResolvedAtIsNotNullOrderByReportedAtDescIdDesc(Limit limit);

    long countByResolvedAtIsNull();

    @Modifying
    @Query("update PlayerReport r set r.resolvedBy = null where r.resolvedBy = :userId")
    int forgetResolver(@Param("userId") UUID userId);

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
