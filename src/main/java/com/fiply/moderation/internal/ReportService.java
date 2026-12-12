package com.fiply.moderation.internal;

import com.fiply.moderation.internal.domain.PlayerReport;
import com.fiply.moderation.internal.domain.PlayerReportRepository;
import com.fiply.moderation.internal.domain.ReportCount;
import com.fiply.moderation.internal.port.CurrentUserPort;
import com.fiply.moderation.internal.port.UserDirectoryPort;
import com.fiply.shared.events.AdminActionEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportService {

    static final int MAX_LIMIT = 500;
    static final int DAILY_REPORTS = 10;
    static final Duration REPORT_WINDOW = Duration.ofDays(1);

    private final PlayerReportRepository reportRepository;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectoryPort;
    private final ReportAlert reportAlert;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void report(UUID reportedId, ReportReason reason) {
        UUID reporterId = currentUserPort.currentUserId();
        if (reporterId.equals(reportedId)) {
            throw new SelfReportException();
        }
        if (!userDirectoryPort.isActive(reportedId)) {
            throw new UnknownPlayerException(reportedId);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        requireReportRoom(reporterId, reportedId, now);
        Optional<PlayerReport> previous = reportRepository.findByReporterIdAndReportedIdAndReason(reporterId,
                reportedId, reason);
        UUID reportId = previous.map(PlayerReport::getId).orElseGet(UUID::randomUUID);
        reportRepository.upsert(reportId, reporterId, reportedId, reason.name(), now);
        if (previous.map(report -> report.getResolvedAt() != null).orElse(true)) {
            reportAlert.afterCommit(reportId, reportedId, reason);
        }
    }

    private void requireReportRoom(UUID reporterId, UUID reportedId, OffsetDateTime now) {
        List<OffsetDateTime> recent = reportRepository.findOtherReportTimesSince(reporterId, reportedId,
                now.minus(REPORT_WINDOW));
        if (recent.size() >= DAILY_REPORTS) {
            OffsetDateTime freesUp = recent.get(recent.size() - DAILY_REPORTS).plus(REPORT_WINDOW);
            throw new ReportLimitException(DAILY_REPORTS, Duration.between(now, freesUp));
        }
    }

    @Transactional(readOnly = true)
    public List<ReportView> recent(ReportStatus status, int limit) {
        Limit page = Limit.of(Math.clamp(limit, 1, MAX_LIMIT));
        List<PlayerReport> reports = switch (status) {
            case OPEN -> reportRepository.findByResolvedAtIsNullOrderByReportedAtDescIdDesc(page);
            case RESOLVED -> reportRepository.findByResolvedAtIsNotNullOrderByReportedAtDescIdDesc(page);
            case ALL -> reportRepository.findAllByOrderByReportedAtDescIdDesc(page);
        };
        if (reports.isEmpty()) {
            return List.of();
        }
        Set<UUID> reportedIds = reports.stream().map(PlayerReport::getReportedId).collect(Collectors.toSet());
        Set<UUID> involved = new HashSet<>(reportedIds);
        reports.forEach(report -> involved.add(report.getReporterId()));
        Map<UUID, String> logins = userDirectoryPort.logins(involved);
        Map<UUID, Long> counts = reportRepository.countByReported(reportedIds).stream()
                .collect(Collectors.toMap(ReportCount::reportedId, ReportCount::reports));
        return reports.stream()
                .map(report -> new ReportView(report.getId(), report.getReporterId(),
                        logins.get(report.getReporterId()), report.getReportedId(),
                        logins.get(report.getReportedId()), counts.getOrDefault(report.getReportedId(), 0L),
                        report.getReason(), report.getReportedAt(), report.getResolvedAt(), report.getResolvedBy(),
                        report.getResolutionNote()))
                .toList();
    }

    @Transactional(readOnly = true)
    public long openCount() {
        return reportRepository.countByResolvedAtIsNull();
    }

    @Transactional
    public void resolve(UUID reportId, String note) {
        String trimmed = note == null || note.isBlank() ? null : note.trim();
        OffsetDateTime now = OffsetDateTime.now(clock);
        report(reportId).resolve(currentUserPort.currentUserId(), trimmed, now);
        eventPublisher.publishEvent(AdminActionEvent.of(currentUserPort.currentUserId(), "RESOLVE_REPORT", "REPORT",
                reportId, null, now));
    }

    @Transactional
    public void reopen(UUID reportId) {
        report(reportId).reopen();
        eventPublisher.publishEvent(AdminActionEvent.of(currentUserPort.currentUserId(), "REOPEN_REPORT", "REPORT",
                reportId, null, OffsetDateTime.now(clock)));
    }

    private PlayerReport report(UUID reportId) {
        return reportRepository.findById(reportId).orElseThrow(() -> new ReportNotFoundException(reportId));
    }

    @Transactional
    public int forget(UUID userId) {
        reportRepository.forgetResolver(userId);
        return reportRepository.deleteInvolving(userId);
    }
}
