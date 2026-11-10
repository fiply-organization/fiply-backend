package com.fiply.users.internal.identity;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class EmailCodeConcurrencyIntegrationTest {

    private static final String CODE = "123456";
    private static final int RACERS = 12;

    @Autowired
    EmailCodeService emailCodeService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private String pendingCode() {
        String email = "race." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        jdbcTemplate.update("insert into email_login_codes (id, email, purpose, code_hash, created_at, expires_at) "
                        + "values (?, ?, 'LOGIN', ?, now(), now() + interval '10 minutes')",
                UUID.randomUUID(), email, Tokens.sha256Hex(CODE));
        return email;
    }

    private List<Boolean> race(String email, String code) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(RACERS);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Callable<Boolean>> attempts = new ArrayList<>();
            for (int i = 0; i < RACERS; i++) {
                attempts.add(() -> {
                    start.await();
                    try {
                        emailCodeService.verify(email, code);
                        return true;
                    } catch (InvalidCredentialsException e) {
                        return false;
                    }
                });
            }
            List<Future<Boolean>> futures = attempts.stream().map(executor::submit).toList();
            start.countDown();
            List<Boolean> results = new ArrayList<>();
            for (Future<Boolean> future : futures) {
                try {
                    results.add(future.get());
                } catch (ExecutionException e) {
                    throw new IllegalStateException(e.getCause());
                }
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void parallelWrongGuessesCannotSpendMoreThanFiveTries() throws Exception {
        String email = pendingCode();

        race(email, "000000");

        assertThat(jdbcTemplate.queryForObject(
                "select attempts from email_login_codes where email = ?", Integer.class, email)).isEqualTo(5);
        assertThatThrownBy(() -> emailCodeService.verify(email, CODE))
                .as("the right code no longer helps once the tries are gone")
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void parallelRightCodesSignInExactlyOnce() throws Exception {
        String email = pendingCode();

        List<Boolean> results = race(email, CODE);

        assertThat(results.stream().filter(Boolean::booleanValue).count()).isEqualTo(1);
    }
}
