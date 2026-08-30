package com.typer.achievements.internal;

import com.typer.achievements.internal.domain.UnlockedAchievementRepository;
import com.typer.achievements.internal.port.CurrentUserPort;
import com.typer.achievements.internal.port.PlayerRecordPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AchievementServiceTest {

    private static final UUID USER = UUID.randomUUID();
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-08-30T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    UnlockedAchievementRepository repository;

    @Mock
    PlayerRecordPort playerRecordPort;

    @Mock
    CurrentUserPort currentUserPort;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private AchievementService service() {
        return new AchievementService(repository, playerRecordPort, currentUserPort, eventPublisher, CLOCK);
    }

    private List<String> codesWritten() {
        ArgumentCaptor<String> codes = ArgumentCaptor.forClass(String.class);
        verify(repository, atLeastOnce()).unlock(any(), eq(USER), codes.capture(), eq(NOW));
        return codes.getAllValues();
    }

    @Test
    void unlockEarned_writesTheBadgesTheRecordHasReachedAndNoOthers() {
        when(playerRecordPort.of(USER)).thenReturn(new PlayerRecord(12, 1, 0, 40));
        when(repository.findBadgesOf(USER)).thenReturn(List.of());

        service().unlockEarned(USER);

        assertThat(codesWritten())
                .as("twelve settled bets and one exact score, so nothing that needs a hundred of anything")
                .containsExactlyInAnyOrder("FIRST_BET_SETTLED", "TEN_BETS_SETTLED", "FIRST_EXACT_SCORE");
    }

    @Test
    void unlockEarned_deliveredTwice_doesNotRewriteWhatIsAlreadyThere() {
        when(playerRecordPort.of(USER)).thenReturn(new PlayerRecord(12, 0, 0, 0));
        when(repository.findBadgesOf(USER)).thenReturn(List.of(
                new UnlockedBadge(Achievement.FIRST_BET_SETTLED, NOW.minusDays(1))));

        service().unlockEarned(USER);

        assertThat(codesWritten()).containsExactly("TEN_BETS_SETTLED");
    }

    @Test
    void unlockEarned_playerWithNothingSettled_earnsNothing() {
        when(playerRecordPort.of(USER)).thenReturn(new PlayerRecord(0, 0, 0, 0));
        when(repository.findBadgesOf(USER)).thenReturn(List.of());

        service().unlockEarned(USER);

        verify(repository, never()).unlock(any(), any(), any(), any());
    }

    @Test
    void unlockEarned_announcesOnlyTheRowsItActuallyWrote() {
        when(playerRecordPort.of(USER)).thenReturn(new PlayerRecord(12, 0, 0, 0));
        when(repository.findBadgesOf(USER)).thenReturn(List.of());
        when(repository.unlock(any(), eq(USER), eq("FIRST_BET_SETTLED"), eq(NOW))).thenReturn(1);
        when(repository.unlock(any(), eq(USER), eq("TEN_BETS_SETTLED"), eq(NOW))).thenReturn(0);

        service().unlockEarned(USER);

        ArgumentCaptor<AchievementsUnlocked> published = ArgumentCaptor.forClass(AchievementsUnlocked.class);
        verify(eventPublisher).publishEvent(published.capture());
        assertThat(published.getValue().codes())
                .as("a row another delivery had already written is not announced a second time")
                .containsExactly(Achievement.FIRST_BET_SETTLED);
    }

    @Test
    void unlockEarned_withNothingNewToShow_staysQuiet() {
        when(playerRecordPort.of(USER)).thenReturn(new PlayerRecord(0, 0, 0, 0));
        when(repository.findBadgesOf(USER)).thenReturn(List.of());

        service().unlockEarned(USER);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void of_listsEveryBadgeWithProgressCappedAtItsTarget() {
        when(playerRecordPort.of(USER)).thenReturn(new PlayerRecord(600, 0, 0, 0));
        when(repository.findBadgesOf(USER)).thenReturn(List.of(
                new UnlockedBadge(Achievement.FIRST_BET_SETTLED, NOW)));

        List<AchievementView> views = service().of(USER);

        assertThat(views).hasSize(Achievement.values().length);
        assertThat(views).filteredOn(view -> view.code() == Achievement.TEN_BETS_SETTLED)
                .singleElement()
                .satisfies(view -> {
                    assertThat(view.progress()).as("600 settled bets do not make a bar 60 times too long")
                            .isEqualTo(10);
                    assertThat(view.target()).isEqualTo(10);
                    assertThat(view.unlocked()).isFalse();
                });
        assertThat(views).filteredOn(view -> view.code() == Achievement.FIRST_BET_SETTLED)
                .singleElement()
                .satisfies(view -> {
                    assertThat(view.unlocked()).isTrue();
                    assertThat(view.unlockedAt()).isEqualTo(NOW);
                });
    }
}
