package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PredictionTally;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.fiply.users.AvatarFixtures.BEARDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlayerComparisonServiceTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID PEER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-0000000000cc");

    @Mock
    UserPredictionRepository repository;
    @Mock
    GroupContextPort groupContextPort;
    @Mock
    CurrentUserPort currentUserPort;
    @Mock
    UserDirectoryPort userDirectoryPort;

    private PlayerComparisonService service() {
        return new PlayerComparisonService(repository, groupContextPort, currentUserPort, userDirectoryPort);
    }

    private void signedIn() {
        when(currentUserPort.currentUserId()).thenReturn(ME);
    }

    @Test
    void putsBothPlayersSideBySide() {
        signedIn();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));
        when(repository.tallyByUser(ME)).thenReturn(new PredictionTally(8L, 5L, 42L, 56L));
        when(repository.tallyByUser(PEER)).thenReturn(new PredictionTally(0L, 0L, 0L, 0L));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", BEARDED)));

        PlayerComparison comparison = service().compare(PEER);

        assertThat(comparison.me().login()).isEqualTo("karol");
        assertThat(comparison.me().predictions()).isEqualTo(8);
        assertThat(comparison.me().points()).isEqualTo(42);
        assertThat(comparison.me().accuracy()).isEqualTo(0.75);
        assertThat(comparison.them().login()).isEqualTo("patryk");
        assertThat(comparison.them().avatar()).isEqualTo(BEARDED);
        assertThat(comparison.them().accuracy())
                .as("nothing settled yet is not the same as being wrong every time")
                .isNull();
    }

    @Test
    void somebodyOutsideMyGroupsCannotBeCompared() {
        signedIn();
        when(groupContextPort.groupPeers(ME)).thenReturn(Set.of(ME, PEER));

        assertThatThrownBy(() -> service().compare(STRANGER))
                .isInstanceOf(UserNotVisibleException.class);
        verify(repository, never()).tallyByUser(STRANGER);
    }

    @Test
    void comparingYourselfIsRefusedRatherThanAnsweredTwice() {
        signedIn();

        assertThatThrownBy(() -> service().compare(ME))
                .isInstanceOf(UserNotVisibleException.class);
    }
}
