package com.typer.users.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailLoginCodeRepository extends JpaRepository<EmailLoginCode, UUID> {

    Optional<EmailLoginCode> findFirstByEmailAndConsumedAtIsNullOrderByCreatedAtDesc(String email);

    List<EmailLoginCode> findByEmailAndConsumedAtIsNull(String email);
}
