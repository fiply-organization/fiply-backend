package com.fiply.users.internal.identity;

import com.fiply.IntegrationTest;
import com.fiply.config.mail.MailQueue;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserRepository;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@IntegrationTest
class CodeMailLimitsIntegrationTest {

    private static final String ADDRESS = "limits@codes.test";
    private static final String PLAYER_ADDRESS = "player-limits@codes.test";

    @Autowired
    EmailCodeService emailCodeService;

    @Autowired
    ReviewAccountLock reviewAccountLock;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    UserRepository userRepository;

    @MockitoBean
    MailQueue mailQueue;

    @AfterEach
    void cleanUp() {
        redis.delete("auth:codesends:all");
        redis.delete("auth:codesends:newcomers");
        redis.delete("auth:review:failures");
        redis.delete(redis.keys("auth:code*:*" + Tokens.sha256Hex(ADDRESS)));
        redis.delete(redis.keys("auth:code*:*" + Tokens.sha256Hex(PLAYER_ADDRESS)));
        jdbcTemplate.update("delete from email_login_codes where email in (?, ?)", ADDRESS, PLAYER_ADDRESS);
        jdbcTemplate.update("delete from users where email = ?", PLAYER_ADDRESS);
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
    void onceTheNewcomerBudgetIsSpentCodesToUnknownAddressesAreQuietlyWithheld() {
        redis.opsForValue().set("auth:codesends:newcomers", "400", Duration.ofMinutes(30));

        emailCodeService.start(ADDRESS, Language.EN);

        verify(mailQueue, never()).enqueueCode(any());
        assertThat(jdbcTemplate.queryForObject("select count(*) from email_login_codes where email = ?",
                Integer.class, ADDRESS)).isZero();
        assertThat(redis.opsForValue().get("auth:codesends:all"))
                .as("a withheld code must not eat into the budget the existing players sign in with")
                .isNull();
    }

    @Test
    void aPlayerWithAnAccountStillGetsACodeWhileTheNewcomerBudgetIsSpent() {
        userRepository.saveAndFlush(User.provision("limitsplayer", PLAYER_ADDRESS, Language.EN));
        redis.opsForValue().set("auth:codesends:newcomers", "400", Duration.ofMinutes(30));

        emailCodeService.start(PLAYER_ADDRESS, Language.EN);

        verify(mailQueue, times(1)).enqueueCode(any());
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
