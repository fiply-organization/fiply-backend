package com.typer.users.internal;

import com.typer.IntegrationTest;
import com.typer.users.internal.domain.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class LoginUniquenessIntegrationTest {

    private static final UUID PAWEL = UUID.fromString("10c00000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("10c00000-0000-0000-0000-000000000002");

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void aPlayerCalledPawel() {
        cleanUp();
        insert(PAWEL, "Paweł", "pawel-case@example.com");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from users where id in (?, ?)", PAWEL, OTHER);
    }

    @Test
    void aNicknameIsTakenWhateverItsCapitals() {
        assertThat(userRepository.existsByLogin("paweł")).isTrue();
        assertThat(userRepository.existsByLogin("PAWEŁ")).isTrue();
        assertThat(userRepository.existsByLogin("Pawel")).as("a different letter is a different name").isFalse();
    }

    @Test
    void theDatabaseRefusesTheSameNicknameInOtherCapitals() {
        assertThatThrownBy(() -> insert(OTHER, "PAWEŁ", "other-case@example.com"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insert(UUID id, String login, String email) {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, ?, ?, 'USER', 'ACTIVE', 0, now(), now())
                """, id, login, email);
    }
}
