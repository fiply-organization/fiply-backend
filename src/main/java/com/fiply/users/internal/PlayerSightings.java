package com.fiply.users.internal;

import com.fiply.users.internal.domain.ClientKind;
import com.fiply.users.internal.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PlayerSightings {

    static final Duration QUIET_PERIOD = Duration.ofMinutes(10);
    static final Duration SIGN_UP_WINDOW = Duration.ofDays(1);
    private static final String KEY_PREFIX = "users:seen:";

    private final StringRedisTemplate redis;
    private final UserRepository userRepository;
    private final TransactionOperations transactions;
    private final Clock clock;

    public void seen(UUID userId, ClientKind client) {
        try {
            if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(KEY_PREFIX + userId, client.name(), QUIET_PERIOD))) {
                return;
            }
            OffsetDateTime now = OffsetDateTime.now(clock);
            transactions.executeWithoutResult(status ->
                    userRepository.markSeen(userId, now, client.name(), now.minus(SIGN_UP_WINDOW)));
        } catch (DataAccessException e) {
            log.warn("Could not record when player {} was last seen: {}", userId, e.getClass().getSimpleName());
        }
    }
}
