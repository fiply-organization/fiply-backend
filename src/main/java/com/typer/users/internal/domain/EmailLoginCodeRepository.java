package com.typer.users.internal.domain;

import com.typer.users.internal.identity.EmailCodePurpose;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailLoginCodeRepository extends JpaRepository<EmailLoginCode, UUID> {

    Optional<EmailLoginCode> findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
            String email, EmailCodePurpose purpose);

    List<EmailLoginCode> findByEmailAndPurposeAndConsumedAtIsNull(String email, EmailCodePurpose purpose);
}
