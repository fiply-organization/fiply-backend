package com.fiply.users.internal.identity;

import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.Language;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.MessageSource;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.domain.EmailLoginCode;
import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailCodeServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-18T10:00:00Z");
    private static final String EMAIL = "jan@example.com";
    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock
    EmailLoginCodeRepository repository;
    @Mock
    MailQueue mailQueue;
    @Mock
    EmailCodeAttempts attempts;
    @Mock
    EmailCodeAttemptBudget budget;
    @Mock
    EmailCodeSendBudget sendBudget;
    @Mock
    UserRepository userRepository;
    @Mock
    ReviewAccountLock reviewAccountLock;


    private final AuthProperties properties = new AuthProperties("iss", Duration.ofMinutes(15),
            Duration.ofDays(30), Duration.ofSeconds(30), Duration.ofMinutes(10), Duration.ofMinutes(30), "noreply@fiply.test", null,

            new AuthProperties.CodeSends(5, Duration.ofHours(1), Duration.ofSeconds(60)), new AuthProperties.Cookie(true, "Strict"));
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private ReviewAccountProperties reviewAccount = new ReviewAccountProperties(null, null);

    private static MessageSource messages() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return source;
    }

    private EmailCodeService service() {
        return service(TransactionOperations.withoutTransaction());
    }

    private EmailCodeService service(TransactionOperations transactions) {
        lenient().when(attempts.claim(any(), anyInt(), any())).thenReturn(true);
        lenient().when(repository.markConsumed(any(), any())).thenReturn(1);
        lenient().when(sendBudget.spendOne(any(), any(), anyBoolean())).thenReturn(true);
        return new EmailCodeService(repository, attempts, budget, sendBudget, properties, reviewAccount,
                reviewAccountLock, mailQueue,
                userRepository, messages(), clock, transactions);
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
    }

    private static EmailLoginCode loginCode(String code) {
        return EmailLoginCode.issueForLogin(EMAIL, Tokens.sha256Hex(code), now(), now().plusMinutes(5));
    }

    private BrandedMail sentFor(String email, Language languageOfNewcomer) {
        when(repository.findByEmailAndPurposeAndConsumedAtIsNull(email, EmailCodePurpose.LOGIN))
                .thenReturn(List.of());
        when(repository.save(any(EmailLoginCode.class))).thenAnswer(i -> i.getArgument(0));

        service().start(email, languageOfNewcomer);

        ArgumentCaptor<BrandedMail> captor = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue).enqueueCode(captor.capture());
        return captor.getValue();
    }

    @Test
    void start_writesTheCodeInThePlayersOwnLanguage() {
        User player = User.provision("patryk", EMAIL, Language.EN);
        player.changeLanguage(Language.PL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(player));

        BrandedMail sent = sentFor(EMAIL, Language.EN);

        assertThat(sent.subject()).isEqualTo("Kod logowania do Fiply: " + sent.code());
        assertThat(sent.text()).contains("Kod wygasa za 10 min.");
    }

    @Test
    void start_writesToAnAddressWithNoAccountInTheLanguageTheAppAskedFor() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        BrandedMail sent = sentFor(EMAIL, Language.PL);

        assertThat(sent.subject())
                .as("a newcomer has no stored language yet, so the phone's language decides")
                .startsWith("Kod logowania do Fiply: ");
        assertThat(sent.locale()).isEqualTo(Language.PL.locale());
    }

    @Test
    void start_fallsBackToEnglishForAnAddressWithNoAccount() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        BrandedMail sent = sentFor(EMAIL, Language.EN);

        assertThat(sent.subject())
                .as("sign-in codes go to addresses that may not have an account, and must not say so")
                .isEqualTo("Fiply sign-in code: " + sent.code());
        assertThat(sent.text()).contains("It expires in 10 minutes.");
    }

    @Test
    void start_persistsHashedCodeAndEmailsIt() {
        when(repository.findByEmailAndPurposeAndConsumedAtIsNull(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(List.of());
        when(repository.save(any(EmailLoginCode.class))).thenAnswer(i -> i.getArgument(0));

        service().start(EMAIL, Language.EN);

        ArgumentCaptor<EmailLoginCode> codeCaptor = ArgumentCaptor.forClass(EmailLoginCode.class);
        verify(repository).save(codeCaptor.capture());
        assertThat(codeCaptor.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(codeCaptor.getValue().getPurpose()).isEqualTo(EmailCodePurpose.LOGIN);
        assertThat(codeCaptor.getValue().getUserId()).isNull();
        assertThat(codeCaptor.getValue().getExpiresAt()).isEqualTo(now().plusMinutes(10));

        ArgumentCaptor<BrandedMail> mailCaptor = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue).enqueueCode(mailCaptor.capture());
        assertThat(mailCaptor.getValue().to()).isEqualTo(EMAIL);
        assertThat(mailCaptor.getValue().code()).matches("\\d{6}");
    }

    @Test
    void start_forTheReviewAccount_storesItsFixedCodeAndSendsNoMail() {
        reviewAccount = new ReviewAccountProperties(" Review@Example.com ", "170426");
        when(repository.findByEmailAndPurposeAndConsumedAtIsNull("review@example.com", EmailCodePurpose.LOGIN))
                .thenReturn(List.of());
        when(repository.save(any(EmailLoginCode.class))).thenAnswer(i -> i.getArgument(0));

        service().start("review@example.com", Language.EN);

        ArgumentCaptor<EmailLoginCode> codeCaptor = ArgumentCaptor.forClass(EmailLoginCode.class);
        verify(repository).save(codeCaptor.capture());
        assertThat(codeCaptor.getValue().matches(Tokens.sha256Hex("170426"))).isTrue();
        verify(mailQueue, never()).enqueueCode(any());
    }

    @Test
    void start_forAnyOtherAddress_ignoresTheReviewCode() {
        reviewAccount = new ReviewAccountProperties("review@example.com", "170426");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        BrandedMail sent = sentFor(EMAIL, Language.EN);

        assertThat(sent.code()).matches("\\d{6}");
    }

    @Test
    void verify_aWrongCodeForTheReviewAccountCountsTowardsItsLock() {
        reviewAccount = new ReviewAccountProperties("review@example.com", "170426");
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                "review@example.com", EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(EmailLoginCode.issueForLogin("review@example.com",
                        Tokens.sha256Hex("170426"), now(), now().plusMinutes(5))));

        assertThatThrownBy(() -> service().verify("review@example.com", "000000"))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(reviewAccountLock).recordFailure();
    }

    @Test
    void verify_aLockedReviewAccountRefusesEvenItsRightCode() {
        reviewAccount = new ReviewAccountProperties("review@example.com", "170426");
        when(reviewAccountLock.isLocked()).thenReturn(true);

        assertThatThrownBy(() -> service().verify("review@example.com", "170426"))
                .as("every fresh code used to bring five new guesses at the same fixed secret")
                .isInstanceOf(InvalidCredentialsException.class);

        verify(repository, never()).markConsumed(any(), any());
    }

    @Test
    void verify_anyOtherAddressNeverTouchesTheReviewLock() {
        reviewAccount = new ReviewAccountProperties("review@example.com", "170426");
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(loginCode("123456")));

        assertThatThrownBy(() -> service().verify(EMAIL, "000000")).isInstanceOf(InvalidCredentialsException.class);

        verifyNoInteractions(reviewAccountLock);
    }

    @Test
    void reviewAccount_refusesACodeTheAppCannotType() {
        assertThatThrownBy(() -> new ReviewAccountProperties("review@example.com", "17042609"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ReviewAccountProperties("review@example.com", ""))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void startEmailChange_bindsTheCodeToTheRequestingPlayer() {
        when(repository.findByEmailAndPurposeAndConsumedAtIsNull(EMAIL, EmailCodePurpose.EMAIL_CHANGE))
                .thenReturn(List.of());
        when(repository.save(any(EmailLoginCode.class))).thenAnswer(i -> i.getArgument(0));

        service().startEmailChange(EMAIL, PLAYER);

        ArgumentCaptor<EmailLoginCode> codeCaptor = ArgumentCaptor.forClass(EmailLoginCode.class);
        verify(repository).save(codeCaptor.capture());
        assertThat(codeCaptor.getValue().getPurpose()).isEqualTo(EmailCodePurpose.EMAIL_CHANGE);
        assertThat(codeCaptor.getValue().getUserId()).isEqualTo(PLAYER);
        verify(mailQueue).enqueueCode(any(BrandedMail.class));
    }

    @Test
    void verify_acceptsCorrectCodeAndConsumesIt() {
        EmailLoginCode code = loginCode("123456");
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(code));

        VerifiedIdentity identity = service().verify(EMAIL, "123456");

        assertThat(identity.provider()).isEqualTo(Provider.EMAIL);
        assertThat(identity.subject()).isEqualTo(EMAIL);
        assertThat(identity.emailVerified()).isTrue();
        verify(attempts).claim(code.getId(), 5, now());
        verify(repository).markConsumed(code.getId(), now());
    }

    @Test
    void verify_expiredCode_saysSoBecauseThatAsksThePlayerForSomethingElse() {
        EmailLoginCode code = EmailLoginCode.issueForLogin(EMAIL, Tokens.sha256Hex("123456"),
                now().minusMinutes(30), now().minusMinutes(20));
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class)
                .extracting(e -> ((InvalidCredentialsException) e).codeExpired())
                .as("asking for a fresh code and correcting the digits are different actions")
                .isEqualTo(true);
    }

    @Test
    void verify_addressWithNoPendingCode_isNotReportedAsExpired() {
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class)
                .extracting(e -> ((InvalidCredentialsException) e).codeExpired())
                .as("an address we deliberately sent nothing to must answer like a wrong guess, not like "
                        + "an address that had a code")
                .isEqualTo(false);
    }

    @Test
    void start_storesTheCodeInItsOwnTransactionAndMailsItOnlyAfterTheCommit() {
        AtomicBoolean inTransaction = new AtomicBoolean();
        TransactionOperations tracking = new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                inTransaction.set(true);
                try {
                    return action.doInTransaction(null);
                } finally {
                    inTransaction.set(false);
                }
            }
        };
        when(repository.findByEmailAndPurposeAndConsumedAtIsNull(EMAIL, EmailCodePurpose.LOGIN)).thenReturn(List.of());
        when(repository.save(any(EmailLoginCode.class))).thenAnswer(i -> {
            assertThat(inTransaction).as("the code is written inside the transaction").isTrue();
            return i.getArgument(0);
        });
        doAnswer(i -> {
            assertThat(inTransaction)
                    .as("a slow SMTP server must not hold a database connection")
                    .isFalse();
            return null;
        }).when(mailQueue).enqueueCode(any(BrandedMail.class));

        service(tracking).start(EMAIL, Language.EN);

        verify(mailQueue).enqueueCode(any(BrandedMail.class));
    }

    @Test
    void start_asksTheSendBudgetBeforeIssuingAnything() {
        doThrow(new TooManyCodeRequestsException(Duration.ofMinutes(12)))
                .when(sendBudget).spendOne(any(), any(), anyBoolean());

        assertThatThrownBy(() -> service().start(EMAIL, Language.EN))
                .isInstanceOf(TooManyCodeRequestsException.class);

        verify(repository, never()).save(any(EmailLoginCode.class));
        verifyNoInteractions(mailQueue);
        verify(budget, never()).refill(EMAIL, EmailCodePurpose.LOGIN);
    }

    @Test
    void start_withheldByTheNewcomerBudgetIssuesNothingAndStillAnswers() {
        EmailCodeService service = service();
        when(sendBudget.spendOne(EMAIL, EmailCodePurpose.LOGIN, true)).thenReturn(false);

        service.start(EMAIL, Language.EN);

        verify(repository, never()).save(any(EmailLoginCode.class));
        verifyNoInteractions(mailQueue);
        verify(budget, never()).refill(EMAIL, EmailCodePurpose.LOGIN);
    }

    @Test
    void verify_wrongCode_recordsAttemptAndThrows() {
        EmailLoginCode code = loginCode("123456");
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service().verify(EMAIL, "000000"))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(attempts).claim(code.getId(), 5, now());
        verify(repository, never()).markConsumed(any(), any());
    }

    @Test
    void theFailedAttemptIsCountedOutsideTheCallersTransaction() {
        EmailLoginCode code = EmailLoginCode.issueForEmailChange(EMAIL, PLAYER, Tokens.sha256Hex("123456"),
                now(), now().plusMinutes(5));
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                EMAIL, EmailCodePurpose.EMAIL_CHANGE)).thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service().confirmEmailChange(EMAIL, "000000", PLAYER))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(attempts).claim(code.getId(), 5, now());
        verify(repository, never()).markConsumed(any(), any());
    }

    @Test
    void anAttemptThatLosesTheRaceForTheLastTryIsRejectedWithoutComparingTheCode() {
        EmailLoginCode code = loginCode("123456");
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(code));
        EmailCodeService service = service();
        when(attempts.claim(code.getId(), 5, now())).thenReturn(false);

        assertThatThrownBy(() -> service.verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(repository, never()).markConsumed(any(), any());
    }

    @Test
    void aCodeAnotherRequestConsumedFirstIsRejected() {
        EmailLoginCode code = loginCode("123456");
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(code));
        EmailCodeService service = service();
        when(repository.markConsumed(code.getId(), now())).thenReturn(0);

        assertThatThrownBy(() -> service.verify(EMAIL, "123456"))
                .as("one code signs in once, even when two taps race")
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void verify_tooManyAttempts_throws() {
        EmailLoginCode code = loginCode("123456");
        ReflectionTestUtils.setField(code, "attempts", 5);
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void verify_expiredCode_throws() {
        EmailLoginCode expired = EmailLoginCode.issueForLogin(EMAIL, Tokens.sha256Hex("123456"),
                now().minusMinutes(30), now().minusMinutes(20));
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void aRejectedCodeSaysHowManyTriesAreLeft() {
        EmailLoginCode code = loginCode("123456");
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.of(code));
        when(budget.spendOne(EMAIL, EmailCodePurpose.LOGIN, 5)).thenReturn(3);

        assertThatThrownBy(() -> service().verify(EMAIL, "000000"))
                .isInstanceOf(InvalidCredentialsException.class)
                .extracting(thrown -> ((InvalidCredentialsException) thrown).attemptsLeft())
                .isEqualTo(3);
    }

    @Test
    void anAddressWithNoPendingCodeCountsDownJustTheSame() {
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL,
                EmailCodePurpose.EMAIL_CHANGE)).thenReturn(Optional.empty());
        when(budget.spendOne(EMAIL, EmailCodePurpose.EMAIL_CHANGE, 5)).thenReturn(4);

        assertThatThrownBy(() -> service().confirmEmailChange(EMAIL, "123456", PLAYER))
                .as("a taken address gets no code at all, so a counter tied to the code row would be "
                        + "absent here and present for a free one, which is the enumeration we avoid")
                .isInstanceOf(InvalidCredentialsException.class)
                .extracting(thrown -> ((InvalidCredentialsException) thrown).attemptsLeft())
                .isEqualTo(4);
    }

    @Test
    void startEmailChange_onATakenAddress_issuesACodeItNeverSendsSoTheRefusalLooksIdentical() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);
        when(repository.findByEmailAndPurposeAndConsumedAtIsNull(EMAIL, EmailCodePurpose.EMAIL_CHANGE))
                .thenReturn(List.of());
        when(repository.save(any(EmailLoginCode.class))).thenAnswer(i -> i.getArgument(0));

        service().startEmailChange(EMAIL, PLAYER);

        verify(budget).refill(EMAIL, EmailCodePurpose.EMAIL_CHANGE);
        verifyNoInteractions(mailQueue);
        verify(repository).save(any(EmailLoginCode.class));
    }

    @Test
    void verify_noCode_throws() {
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void verify_neverSeesACodeIssuedForAnEmailChange() {
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL, EmailCodePurpose.LOGIN))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .as("an email-change code must not double as a sign-in code")
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void confirmEmailChange_rejectsACodeBelongingToAnotherPlayer() {
        EmailLoginCode code = EmailLoginCode.issueForEmailChange(EMAIL, PLAYER, Tokens.sha256Hex("123456"),
                now(), now().plusMinutes(5));
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                EMAIL, EmailCodePurpose.EMAIL_CHANGE)).thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service().confirmEmailChange(EMAIL, "123456",
                UUID.fromString("22222222-2222-2222-2222-222222222222")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(attempts, never()).claim(any(), anyInt(), any());
        verify(repository, never()).markConsumed(any(), any());
        verifyNoInteractions(mailQueue);
    }

    @Test
    void confirmEmailChange_acceptsTheOwnersCode() {
        EmailLoginCode code = EmailLoginCode.issueForEmailChange(EMAIL, PLAYER, Tokens.sha256Hex("123456"),
                now(), now().plusMinutes(5));
        when(repository.findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                EMAIL, EmailCodePurpose.EMAIL_CHANGE)).thenReturn(Optional.of(code));

        service().confirmEmailChange(EMAIL, "123456", PLAYER);

        verify(repository).markConsumed(code.getId(), now());
    }
}
