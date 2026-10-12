package com.fiply.moderation.internal.adapter;

import com.fiply.moderation.internal.ReportReason;
import com.fiply.moderation.internal.domain.PlayerReportRepository;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class ModerationPersonalData implements PersonalDataContributor {

    private final PlayerReportRepository reportRepository;

    @Override
    @Transactional(readOnly = true)
    public PersonalDataSection exportFor(UUID userId) {
        List<ReportMade> reports = reportRepository.findByReporterIdOrderByReportedAtDesc(userId).stream()
                .map(report -> new ReportMade(report.getReportedId(), report.getReason(), report.getReportedAt()))
                .toList();
        return new PersonalDataSection("reports", reports);
    }

    private record ReportMade(UUID reportedUserId, ReportReason reason, OffsetDateTime reportedAt) {
    }
}
