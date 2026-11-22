package com.fiply.users.internal.identity;

import com.fiply.users.internal.domain.EmailLoginCode;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmailCodeService {

    private static final int MAX_ATTEMPTS = 5;

    private final EmailLoginCodeRepository repository;
    private final EmailCodeAttempts attempts;
    private final EmailCodeAttemptBudget budget;
    private final EmailCodeSendBudget sendBudget;
    private final AuthProperties properties;
    private final ReviewAccountProperties reviewAccount;
    private final ReviewAccountLock reviewAccountLock;
    private final MailQueue mailQueue;
    private final UserRepository userRepository;
    private final MessageSource messages;
    private final Clock clock;
    private final TransactionOperations transactions;

    public void start(String email, Language languageOfNewcomer) {
        sendBudget.spendOne(email, EmailCodePurpose.LOGIN);
        budget.refill(email, EmailCodePurpose.LOGIN);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<String> reviewCode = reviewAccount.codeFor(email);
        String code = replacePendingCode(email, EmailCodePurpose.LOGIN, now,
                reviewCode.orElseGet(Tokens::sixDigitCode),
                (hash, expiresAt) -> EmailLoginCode.issueForLogin(email, hash, now, expiresAt));
        if (reviewCode.isEmpty()) {
            send(email, "mail.login", code, languageOfAddress(email, languageOfNewcomer));
        }
    }

    public void startEmailChange(String email, UUID userId) {
        sendBudget.spendOne(email, EmailCodePurpose.EMAIL_CHANGE);
        budget.refill(email, EmailCodePurpose.EMAIL_CHANGE);
        OffsetDateTime now = OffsetDateTime.now(clock);
        String code = replacePendingCode(email, EmailCodePurpose.EMAIL_CHANGE, now,
                (hash, expiresAt) -> EmailLoginCode.issueForEmailChange(email, userId, hash, now, expiresAt));
        if (userRepository.existsByEmail(email)) {
            return;
        }
        send(email, "mail.emailChange", code, languageOfPlayer(userId));
    }

    public void startCurrentEmailCheck(String email, UUID userId) {
        sendBudget.spendOne(email, EmailCodePurpose.EMAIL_CHANGE_CURRENT);
        budget.refill(email, EmailCodePurpose.EMAIL_CHANGE_CURRENT);
        OffsetDateTime now = OffsetDateTime.now(clock);
        String code = replacePendingCode(email, EmailCodePurpose.EMAIL_CHANGE_CURRENT, now,
                (hash, expiresAt) -> EmailLoginCode.issueForCurrentEmailCheck(email, userId, hash, now, expiresAt));
        send(email, "mail.emailChangeCurrent", code, languageOfPlayer(userId));
    }

    public void startAdminRoleCheck(String email, UUID userId) {
        sendBudget.spendOne(email, EmailCodePurpose.ADMIN_ROLE);
        budget.refill(email, EmailCodePurpose.ADMIN_ROLE);
        OffsetDateTime now = OffsetDateTime.now(clock);
        String code = replacePendingCode(email, EmailCodePurpose.ADMIN_ROLE, now,
                (hash, expiresAt) -> EmailLoginCode.issueForAdminRole(email, userId, hash, now, expiresAt));
        send(email, "mail.adminRole", code, languageOfPlayer(userId));
    }

    public void confirmAdminRole(String email, String code, UUID userId) {
        consume(email, code, EmailCodePurpose.ADMIN_ROLE, userId);
    }

    public void confirmCurrentEmail(String email, String code, UUID userId) {
        consume(email, code, EmailCodePurpose.EMAIL_CHANGE_CURRENT, userId);
    }

    public VerifiedIdentity verify(String email, String code) {
        consume(email, code, EmailCodePurpose.LOGIN, null);
        return new VerifiedIdentity(Provider.EMAIL, email, email, true);
    }

    public void confirmEmailChange(String email, String code, UUID userId) {
        consume(email, code, EmailCodePurpose.EMAIL_CHANGE, userId);
    }

    private String replacePendingCode(String email, EmailCodePurpose purpose, OffsetDateTime now,
                                      CodeFactory factory) {
        return replacePendingCode(email, purpose, now, Tokens.sixDigitCode(), factory);
    }

    private String replacePendingCode(String email, EmailCodePurpose purpose, OffsetDateTime now, String code,
                                      CodeFactory factory) {
        transactions.executeWithoutResult(status -> {
            repository.findByEmailAndPurposeAndConsumedAtIsNull(email, purpose).forEach(pending -> pending.consume(now));
            repository.save(factory.create(Tokens.sha256Hex(code), now.plus(properties.emailCodeTtl())));
        });
        return code;
    }

    private void consume(String email, String code, EmailCodePurpose purpose, UUID userId) {
        boolean review = purpose == EmailCodePurpose.LOGIN && reviewAccount.isReviewAccount(email);
        if (review && reviewAccountLock.isLocked()) {
            throw rejected(email, purpose, false);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        EmailLoginCode entry = repository
                .findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(email, purpose)
                .orElse(null);
        if (entry == null || !entry.isUsable(now, MAX_ATTEMPTS) || (userId != null && !entry.belongsTo(userId))) {
            throw rejected(email, purpose, entry != null && entry.isExpired(now));
        }
        if (!attempts.claim(entry.getId(), MAX_ATTEMPTS, now) || !entry.matches(Tokens.sha256Hex(code))
                || repository.markConsumed(entry.getId(), now) == 0) {
            if (review) {
                reviewAccountLock.recordFailure();
            }
            throw rejected(email, purpose, false);
        }
    }

    private InvalidCredentialsException rejected(String email, EmailCodePurpose purpose, boolean expired) {
        return new InvalidCredentialsException("Invalid or expired code",
                budget.spendOne(email, purpose, MAX_ATTEMPTS), expired);
    }

    private Language languageOfAddress(String email, Language languageOfNewcomer) {
        return userRepository.findByEmail(email).map(User::getLanguage).orElse(languageOfNewcomer);
    }

    private Language languageOfPlayer(UUID userId) {
        return userRepository.findById(userId).map(User::getLanguage).orElse(Language.EN);
    }

    private void send(String to, String key, String code, Language language) {
        Locale locale = language.locale();
        mailQueue.enqueueCode(BrandedMail.withCode(to, locale,
                messages.getMessage(key + ".subject", new Object[]{code}, locale),
                messages.getMessage(key + ".heading", null, locale),
                messages.getMessage(key + ".intro", null, locale),
                code,
                List.of(messages.getMessage("mail.expiry", new Object[]{properties.emailCodeTtl().toMinutes()}, locale),
                        messages.getMessage("mail.ignore", null, locale))));
    }

    @FunctionalInterface
    private interface CodeFactory {

        EmailLoginCode create(String codeHash, OffsetDateTime expiresAt);
    }
}
