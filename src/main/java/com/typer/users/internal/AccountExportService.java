package com.typer.users.internal;

import com.typer.shared.PersonalDataContributor;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountExportService {

    private final UserRepository userRepository;
    private final CurrentUserPort currentUserPort;
    private final List<PersonalDataContributor> contributors;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AccountExport export() {
        UUID userId = currentUserPort.currentUserId();
        User user = userRepository.findById(userId).orElseThrow(() -> new IllegalStateException("Authenticated token points at a missing user"));

        Map<String, Object> data = new LinkedHashMap<>();
        for (PersonalDataContributor contributor : contributors) {
            PersonalDataContributor.PersonalDataSection section = contributor.exportFor(userId);
            data.put(section.name(), section.data());
        }
        return new AccountExport(
                OffsetDateTime.now(clock),
                new AccountExport.Account(
                        user.getId().toString(),
                        user.getLogin(),
                        user.getEmail(),
                        user.getAvatarUrl(),
                        user.getLanguage().name(),
                        user.getPoints(),
                        user.getCreatedAt()),
                data);
    }
}
