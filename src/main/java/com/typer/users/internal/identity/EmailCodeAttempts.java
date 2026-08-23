package com.typer.users.internal.identity;

import com.typer.users.internal.domain.EmailLoginCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class EmailCodeAttempts {

    private final EmailLoginCodeRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void countFailure(UUID codeId) {
        repository.countFailedAttempt(codeId);
    }
}
