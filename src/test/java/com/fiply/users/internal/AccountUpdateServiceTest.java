package com.fiply.users.internal;

import com.fiply.shared.LedGroups;
import com.fiply.shared.events.UserDeletedEvent;
import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import com.fiply.users.internal.domain.RefreshToken;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentity;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.EmailChangeTicket;
import com.fiply.users.internal.identity.EmailCodeService;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.SuspendedAccounts;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.users.internal.port.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fiply.users.AvatarFixtures.BEARDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountUpdateServiceTest {

    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SESSION = UUID.fromString("11111111-1111-1111-1111-5e5510000001");
    private static final String CURRENT_EMAIL = "patryk@example.com";
    private static final String NEW_EMAIL = "patryk@new.example.com";

    @Mock
    UserRepository userRepository;
    @Mock
    UserIdentityRepository identityRepository;
    @Mock
    EmailCodeService emailCodeService;
    @Mock
    EmailChangeTicket emailChangeTicket;
    @Mock
    CurrentUserPort currentUserPort;
    @Mock
    RefreshTokenRepository refreshTokenRepository;
    @Mock
    EmailLoginCodeRepository codeRepository;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    SuspendedAccounts suspendedAccounts;

    private static final Instant NOW = Instant.parse("2026-08-22T10:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    AccountUpdateService service;
    User player;
    private final List<LedGroups.LedGroup> ledWithOthers = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new AccountUpdateService(userRepository, identityRepository, refreshTokenRepository,
                emailCodeService, emailChangeTicket, currentUserPort, clock,
                new AccountProperties(Duration.ofDays(30), Duration.ofHours(24), Duration.ofDays(30)),
                new AccountDeletion(identityRepository, refreshTokenRepository, codeRepository, eventPublisher, clock,
                        List.<LedGroups>of(userId -> List.copyOf(ledWithOthers)), suspendedAccounts,
                        new AuthProperties(null, Duration.ofMinutes(15), null, null, null, null, null, null, null,
                                null)));
        player = User.provision("patryk", CURRENT_EMAIL, Language.EN);
        lenient().when(currentUserPort.currentUserId()).thenReturn(PLAYER);
        lenient().when(currentUserPort.currentSessionId()).thenReturn(Optional.of(SESSION));
    }

    private void accountExists() {
        when(userRepository.findById(PLAYER)).thenReturn(Optional.of(player));
    }

    private void signsInByEmail() {
        lenient().when(identityRepository.findByUserIdAndProvider(PLAYER, Provider.EMAIL))
                .thenReturn(List.of(UserIdentity.link(PLAYER, Provider.EMAIL, CURRENT_EMAIL, CURRENT_EMAIL)));
    }

    private void currentAddressAlreadyProven() {
        lenient().when(emailChangeTicket.grantedSession(PLAYER)).thenReturn(Optional.of(SESSION));
    }

    @Test
    void currentAccount_showsWhatTheAccountScreenNeeds() {
        accountExists();

        AccountView view = service.currentAccount();

        assertThat(view.login()).isEqualTo("patryk");
        assertThat(view.email()).isEqualTo(CURRENT_EMAIL);
        assertThat(view.avatar()).isNull();
    }

    @Test
    void changeAvatar_keepsThePartsAsSent() {
        accountExists();

        AccountView view = service.changeAvatar(BEARDED);

        assertThat(view.avatar()).isEqualTo(BEARDED);
        assertThat(player.getAvatar()).isEqualTo(BEARDED);
    }

    @Test
    void changeAvatar_isAllowedWhileTheNicknameIsStillGenerated() {
        accountExists();

        service.changeAvatar(BEARDED);

        assertThat(player.isLoginGenerated()).isTrue();
        assertThat(player.getAvatar()).isEqualTo(BEARDED);
    }

    @Test
    void changeLogin_correctionsDuringOnboardingDoNotStartTheClock() {
        accountExists();
        when(userRepository.existsByLogin(anyString())).thenReturn(false);
        createdAgo(Duration.ofHours(1));

        service.changeLogin("joki");
        service.changeLogin("jokki");
        AccountView third = service.changeLogin("joki");

        assertThat(third.login()).isEqualTo("joki");
        assertThat(third.loginChangeableFrom())
                .as("going back from the avatar step to fix a typo must not lock the name for a month")
                .isNull();
    }

    @Test
    void changeLogin_savingTheAvatarEndsOnboarding() {
        accountExists();
        when(userRepository.existsByLogin(anyString())).thenReturn(false);
        createdAgo(Duration.ofHours(1));
        service.changeLogin("joki");
        service.changeAvatar(BEARDED);

        AccountView changed = service.changeLogin("joki2");

        assertThat(changed.loginChangeableFrom())
                .isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(30));
    }

    @Test
    void changeLogin_anAccountOlderThanADayIsNotOnboardingEvenWithoutAnAvatar() {
        accountExists();
        when(userRepository.existsByLogin(anyString())).thenReturn(false);
        createdAgo(Duration.ofDays(2));
        service.changeLogin("joki");

        AccountView changed = service.changeLogin("joki2");

        assertThat(changed.loginChangeableFrom())
                .as("players who signed up before avatars existed have none, and must not rename at will")
                .isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(30));
    }

    private void createdAgo(Duration age) {
        ReflectionTestUtils.setField(player, "createdAt", OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minus(age));
    }

    @Test
    void changeLogin_takesAFreeNickname() {
        accountExists();
        when(userRepository.existsByLogin("joki")).thenReturn(false);

        AccountView view = service.changeLogin("joki");

        assertThat(view.login()).isEqualTo("joki");
        assertThat(player.getLogin()).isEqualTo("joki");
    }

    @Test
    void changeLogin_takenNickname_isRejected() {
        accountExists();
        when(userRepository.existsByLogin("joki")).thenReturn(true);

        assertThatThrownBy(() -> service.changeLogin("joki"))
                .isInstanceOf(IdentityConflictException.class);

        assertThat(player.getLogin()).as("a rejected change leaves the account alone").isEqualTo("patryk");
    }

    @Test
    void changeLogin_theSameNickname_changesNothing() {
        accountExists();

        AccountView view = service.changeLogin("patryk");

        assertThat(view.login()).isEqualTo("patryk");
        verify(userRepository, never()).existsByLogin(anyString());
    }

    @Test
    void changeLogin_onlyTheCapitalsOfMyOwnNickname_isNotTakenByMe() {
        accountExists();

        AccountView view = service.changeLogin("Patryk");

        assertThat(view.login()).isEqualTo("Patryk");
        verify(userRepository, never()).existsByLogin(anyString());
    }

    @Test
    void changeLogin_theNameChosenInPlaceOfTheGeneratedOneDoesNotStartTheClock() {
        accountExists();
        when(userRepository.existsByLogin(anyString())).thenReturn(false);

        service.changeLogin("joki");
        AccountView second = service.changeLogin("joki2");

        assertThat(second.login()).isEqualTo("joki2");
        assertThat(second.loginChangeableFrom()).isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(30));
        assertThatThrownBy(() -> service.changeLogin("joki3"))
                .isInstanceOfSatisfying(LoginChangeTooSoonException.class, refused -> assertThat(refused.changeableFrom())
                        .isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(30)));
        assertThat(player.getLogin()).isEqualTo("joki2");
    }

    @Test
    void changeLogin_thirtyDaysAfterTheLastChange_isAllowedAgain() {
        accountExists();
        when(userRepository.existsByLogin(anyString())).thenReturn(false);
        OffsetDateTime longAgo = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusDays(31);
        player.changeLogin("chosen", longAgo, Duration.ofHours(24));
        player.changeLogin("changed", longAgo, Duration.ofHours(24));

        AccountView view = service.changeLogin("again");

        assertThat(view.login()).isEqualTo("again");
    }

    @Test
    void currentAccount_saysHowTheAccountSignsInAndWhetherTheAddressCanMove() {
        accountExists();
        when(identityRepository.findByUserId(player.getId())).thenReturn(List.of(
                UserIdentity.link(PLAYER, Provider.GOOGLE, "google-subject", CURRENT_EMAIL),
                UserIdentity.link(PLAYER, Provider.EMAIL, CURRENT_EMAIL, CURRENT_EMAIL)));

        AccountView view = service.currentAccount();

        assertThat(view.loginMethods())
                .as("an account linked to both signs in both ways, so this cannot be a single value")
                .containsExactly("EMAIL", "GOOGLE");
        assertThat(view.emailChangeable()).isTrue();
    }

    @Test
    void currentAccount_socialOnlyAccountCannotChangeItsAddress() {
        accountExists();
        when(identityRepository.findByUserId(player.getId())).thenReturn(List.of(
                UserIdentity.link(PLAYER, Provider.GOOGLE, "google-subject", CURRENT_EMAIL)));

        AccountView view = service.currentAccount();

        assertThat(view.loginMethods()).containsExactly("GOOGLE");
        assertThat(view.emailChangeable())
                .as("the screen greys the row out instead of offering a button that cannot work")
                .isFalse();
    }

    @Test
    void startCurrentEmailCheck_sendsTheCodeToTheAddressOnTheAccount() {
        accountExists();
        signsInByEmail();

        service.startCurrentEmailCheck();

        verify(emailCodeService)
                .startCurrentEmailCheck(CURRENT_EMAIL, PLAYER);
    }

    @Test
    void startCurrentEmailCheck_socialOnlyAccount_isRefused() {
        when(identityRepository.findByUserIdAndProvider(PLAYER, Provider.EMAIL)).thenReturn(List.of());

        assertThatThrownBy(() -> service.startCurrentEmailCheck())
                .isInstanceOf(EmailChangeRefusedException.class);

        verifyNoInteractions(emailCodeService);
    }

    @Test
    void confirmCurrentEmail_unlocksTheRestOfTheFlow() {
        accountExists();
        signsInByEmail();

        service.confirmCurrentEmail("123456");

        verify(emailCodeService).confirmCurrentEmail(CURRENT_EMAIL, "123456", PLAYER);
        verify(emailChangeTicket).grant(PLAYER, SESSION);
    }

    @Test
    void confirmCurrentEmail_withoutASession_spendsNoCodeAndUnlocksNothing() {
        signsInByEmail();
        when(currentUserPort.currentSessionId()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.confirmCurrentEmail("123456"))
                .isInstanceOf(EmailChangeRefusedException.class)
                .as("the confirmation belongs to one session, so a token without one has nowhere to keep it")
                .extracting(refused -> ((EmailChangeRefusedException) refused).reason())
                .isEqualTo(EmailChangeRefusedException.Reason.CURRENT_EMAIL_NOT_CONFIRMED);

        verifyNoInteractions(emailCodeService, emailChangeTicket);
    }

    @Test
    void confirmCurrentEmail_badCode_unlocksNothing() {
        accountExists();
        signsInByEmail();
        doThrow(new InvalidCredentialsException("Invalid or expired code"))
                .when(emailCodeService).confirmCurrentEmail(CURRENT_EMAIL, "000000", PLAYER);

        assertThatThrownBy(() -> service.confirmCurrentEmail("000000"))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(emailChangeTicket, never()).grant(any(), any());
    }

    @Test
    void startEmailChange_withoutProvingTheCurrentAddress_isRefused() {
        signsInByEmail();
        when(emailChangeTicket.grantedSession(PLAYER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.startEmailChange(NEW_EMAIL))
                .isInstanceOf(EmailChangeRefusedException.class)
                .extracting(refused -> ((EmailChangeRefusedException) refused).reason())
                .as("a stolen session must not be able to walk the address away on its own")
                .isEqualTo(EmailChangeRefusedException.Reason.CURRENT_EMAIL_NOT_CONFIRMED);

        verifyNoInteractions(emailCodeService);
    }

    @Test
    void confirmEmailChange_spendsTheConfirmationSoTheNextChangeStartsOver() {
        accountExists();
        signsInByEmail();
        currentAddressAlreadyProven();

        service.confirmEmailChange(NEW_EMAIL, "123456");

        verify(emailChangeTicket).revoke(PLAYER);
    }

    @Test
    void confirmEmailChange_signsOutEveryOtherDeviceButKeepsThisOne() {
        accountExists();
        signsInByEmail();
        currentAddressAlreadyProven();
        OffsetDateTime issued = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusDays(1);
        RefreshToken thisPhone = RefreshToken.issue(PLAYER, "this", issued, issued.plusDays(30));
        RefreshToken otherPhone = RefreshToken.issue(PLAYER, "other", issued, issued.plusDays(30));
        when(currentUserPort.currentSessionId()).thenReturn(Optional.of(thisPhone.getId()));
        when(emailChangeTicket.grantedSession(PLAYER)).thenReturn(Optional.of(thisPhone.getId()));
        when(refreshTokenRepository.findByUserIdAndRevokedAtIsNull(PLAYER)).thenReturn(List.of(thisPhone, otherPhone));

        service.confirmEmailChange(NEW_EMAIL, "123456");

        assertThat(otherPhone.isRevoked()).as("whoever else holds a session must sign in with the new address").isTrue();
        assertThat(thisPhone.isRevoked()).as("the device that made the change stays signed in").isFalse();
    }

    @Test
    void startEmailChange_leavesTheTakenAddressDecisionToTheCodeServiceWhereTheCounterLives() {
        accountExists();
        signsInByEmail();
        currentAddressAlreadyProven();

        service.startEmailChange(NEW_EMAIL);

        verify(emailCodeService).startEmailChange(NEW_EMAIL, PLAYER);
        verify(userRepository, never()).existsByEmail(NEW_EMAIL);
    }

    @Test
    void startEmailChange_addressAlreadyOnThisAccount_isRejected() {
        accountExists();
        signsInByEmail();
        currentAddressAlreadyProven();

        assertThatThrownBy(() -> service.startEmailChange(CURRENT_EMAIL))
                .isInstanceOf(IdentityConflictException.class);

        verifyNoInteractions(emailCodeService);
    }

    @Test
    void confirmEmailChange_movesTheSignInIdentityToTheNewAddress() {
        accountExists();
        currentAddressAlreadyProven();
        UserIdentity previous = UserIdentity.link(PLAYER, Provider.EMAIL, CURRENT_EMAIL, CURRENT_EMAIL);
        when(identityRepository.findByUserIdAndProvider(PLAYER, Provider.EMAIL)).thenReturn(List.of(previous));

        AccountView view = service.confirmEmailChange(NEW_EMAIL, "123456");

        assertThat(view.email()).isEqualTo(NEW_EMAIL);
        assertThat(player.getEmail()).isEqualTo(NEW_EMAIL);
        verify(identityRepository).deleteAll(List.of(previous));
        ArgumentCaptor<UserIdentity> linked = ArgumentCaptor.forClass(UserIdentity.class);
        verify(identityRepository).save(linked.capture());
        assertThat(linked.getValue().getSubject())
                .as("the old address must stop being a way in")
                .isEqualTo(NEW_EMAIL);
    }

    @Test
    void confirmEmailChange_socialOnlyAccount_isRefusedBecauseTheProviderOwnsTheAddress() {
        when(identityRepository.findByUserIdAndProvider(PLAYER, Provider.EMAIL)).thenReturn(List.of());

        assertThatThrownBy(() -> service.confirmEmailChange(NEW_EMAIL, "123456"))
                .isInstanceOf(EmailChangeRefusedException.class)
                .extracting(refused -> ((EmailChangeRefusedException) refused).reason())
                .isEqualTo(EmailChangeRefusedException.Reason.PROVIDER_OWNS_EMAIL);

        assertThat(player.getEmail())
                .as("Google would send the old address at the next sign-in and the two would disagree")
                .isEqualTo(CURRENT_EMAIL);
        verifyNoInteractions(emailCodeService);
    }

    @Test
    void confirmEmailChange_badCode_changesNothing() {
        signsInByEmail();
        currentAddressAlreadyProven();
        doThrow(new InvalidCredentialsException("Invalid or expired code"))
                .when(emailCodeService).confirmEmailChange(NEW_EMAIL, "000000", PLAYER);

        assertThatThrownBy(() -> service.confirmEmailChange(NEW_EMAIL, "000000"))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(player.getEmail()).isEqualTo(CURRENT_EMAIL);
        verify(identityRepository, never()).save(any(UserIdentity.class));
    }

    @Test
    void deleteAccount_anonymisesRevokesAndAnnouncesIt() {
        accountExists();
        UserIdentity identity = UserIdentity.link(player.getId(), Provider.EMAIL, CURRENT_EMAIL, CURRENT_EMAIL);
        when(identityRepository.findByUserId(player.getId())).thenReturn(List.of(identity));
        RefreshToken token = RefreshToken.issue(player.getId(), "hash",
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC), OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(30));
        when(refreshTokenRepository.findByUserIdAndRevokedAtIsNull(player.getId())).thenReturn(List.of(token));

        service.deleteAccount();

        assertThat(player.getLogin()).as("the nickname stops identifying anybody").startsWith("deleted_");
        assertThat(player.getEmail()).doesNotContain("patryk");
        assertThat(player.isDeleted()).isTrue();
        assertThat(token.isRevoked()).as("a live session must not survive the deletion").isTrue();
        verify(identityRepository).deleteAll(List.of(identity));
        verify(codeRepository).deleteAllOfUser(player.getId(), CURRENT_EMAIL);
        verify(eventPublisher).publishEvent(new UserDeletedEvent(player.getId(), NOW));
        verify(suspendedAccounts).markDeleted(player.getId(), Duration.ofMinutes(15));
    }

    @Test
    void deleteAccount_whileRunningAGroupWithOthers_isRefusedAndNamesTheGroups() {
        accountExists();
        LedGroups.LedGroup group = new LedGroups.LedGroup(UUID.randomUUID(), "Ekipa z pracy");
        ledWithOthers.add(group);

        assertThatThrownBy(() -> service.deleteAccount())
                .isInstanceOfSatisfying(AccountDeletionRefusedException.class,
                        e -> assertThat(e.groups()).containsExactly(group));

        assertThat(player.isDeleted()).isFalse();
        verify(eventPublisher, never()).publishEvent(any(UserDeletedEvent.class));
    }

    @Test
    void deleteAccount_twice_changesNothingTheSecondTime() {
        accountExists();
        when(identityRepository.findByUserId(player.getId())).thenReturn(List.of());
        when(refreshTokenRepository.findByUserIdAndRevokedAtIsNull(player.getId())).thenReturn(List.of());

        service.deleteAccount();
        String anonymised = player.getLogin();
        service.deleteAccount();

        assertThat(player.getLogin()).isEqualTo(anonymised);
        verify(eventPublisher, times(1)).publishEvent(any(UserDeletedEvent.class));
    }

    @Test
    void confirmEmailChange_addressTakenSinceTheCodeWasSent_isRejected() {
        signsInByEmail();
        currentAddressAlreadyProven();
        when(userRepository.existsByEmail(NEW_EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> service.confirmEmailChange(NEW_EMAIL, "123456"))
                .isInstanceOf(IdentityConflictException.class);

        assertThat(player.getEmail()).isEqualTo(CURRENT_EMAIL);
        verify(identityRepository, never()).save(any(UserIdentity.class));
    }
}
