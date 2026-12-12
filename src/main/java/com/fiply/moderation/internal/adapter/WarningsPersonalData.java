package com.fiply.moderation.internal.adapter;

import com.fiply.moderation.internal.WarningService;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class WarningsPersonalData implements PersonalDataContributor {

    private final WarningService warningService;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        List<WarningGiven> warnings = warningService.warningsOf(userId).stream()
                .map(warning -> new WarningGiven(warning.message(), warning.warnedAt(), warning.acknowledgedAt()))
                .toList();
        return new PersonalDataSection("warnings", warnings);
    }

    private record WarningGiven(String message, OffsetDateTime warnedAt, OffsetDateTime acknowledgedAt) {
    }
}
