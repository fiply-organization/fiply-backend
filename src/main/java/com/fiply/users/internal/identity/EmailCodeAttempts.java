package com.fiply.users.internal.identity;

import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class EmailCodeAttempts {

    private final EmailLoginCodeRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    boolean claim(UUID codeId, int maxAttempts, OffsetDateTime now) {
        return repository.claimAttempt(codeId, maxAttempts, now) == 1;
    }
}
