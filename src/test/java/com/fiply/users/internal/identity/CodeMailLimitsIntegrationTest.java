package com.fiply.users.internal.identity;

import com.fiply.IntegrationTest;
import com.fiply.config.mail.MailQueue;
import com.fiply.users.internal.domain.Language;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@IntegrationTest
class CodeMailLimitsIntegrationTest {

    private static final String ADDRESS = "limits@codes.test";

    @Autowired
    EmailCodeService emailCodeService;

    @Autowired
    ReviewAccountLock reviewAccountLock;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    MailQueue mailQueue;

    @AfterEach
    void cleanUp() {
        redis.delete("auth:codesends:all");
        redis.delete("auth:review:failures");
        redis.delete(redis.keys("auth:code*:*" + Tokens.sha256Hex(ADDRESS)));
        jdbcTemplate.update("delete from email_login_codes where email = ?", ADDRESS);
    }

    @Test
    void onceTheSiteWideHourlyBudgetIsSpentNoCodeGoesOut() {
        redis.opsForValue().set("auth:codesends:all", "1000", Duration.ofMinutes(30));

        assertThatThrownBy(() -> emailCodeService.start(ADDRESS, Language.EN))
                .as("codes sprayed at many different addresses must not drain the sender for everybody")
                .isInstanceOfSatisfying(TooManyCodeRequestsException.class, e ->
                        assertThat(e.retryAfter()).isPositive().isLessThanOrEqualTo(Duration.ofMinutes(30)));
        verify(mailQueue, never()).enqueueCode(any());
    }

    @Test
    void theReviewAccountLocksAfterTenWrongCodesAndStaysLocked() {
        for (int failure = 1; failure < 10; failure++) {
            reviewAccountLock.recordFailure();
        }
        assertThat(reviewAccountLock.isLocked()).isFalse();

        reviewAccountLock.recordFailure();

        assertThat(reviewAccountLock.isLocked()).isTrue();
        assertThat(redis.getExpire("auth:review:failures"))
                .as("the lock lifts by itself a day after the first wrong code")
                .isPositive();
    }
}
