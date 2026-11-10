package com.fiply.users.internal;

import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
class ExpiredCredentialsCleanupJob {

    static final Duration GRACE = Duration.ofDays(1);

    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailLoginCodeRepository codeRepository;
    private final Clock clock;

    @Scheduled(cron = "${app.account.expired-credentials-cron:0 20 5 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    @SchedulerLock(name = "users.expired-credentials-cleanup")
    void removeExpired() {
        OffsetDateTime before = OffsetDateTime.now(clock).minus(GRACE);
        int tokens = refreshTokenRepository.deleteExpiredBefore(before);
        int codes = codeRepository.deleteExpiredBefore(before);
        log.info("Removed {} expired refresh tokens and {} expired email codes", tokens, codes);
    }
}
