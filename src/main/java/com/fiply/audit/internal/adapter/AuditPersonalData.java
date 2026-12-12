package com.fiply.audit.internal.adapter;

import com.fiply.audit.internal.AdminActionLog;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class AuditPersonalData implements PersonalDataContributor {

    private final AdminActionLog actionLog;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        List<ActionOnAccount> actions = actionLog.concerning(userId).stream()
                .map(entry -> new ActionOnAccount(entry.action(), entry.detail(), entry.actedAt()))
                .toList();
        return new PersonalDataSection("adminActions", actions);
    }

    private record ActionOnAccount(String action, String detail, OffsetDateTime actedAt) {
    }
}
