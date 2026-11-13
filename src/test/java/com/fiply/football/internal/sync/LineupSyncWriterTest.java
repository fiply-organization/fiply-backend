package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureLineupPlayer;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.KitColors;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import com.fiply.shared.events.FixtureLineupsAnnouncedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LineupSyncWriterTest {

    private static final long FIXTURE_API_ID = 9001L;
    private static final Instant NOW = Instant.parse("2026-10-15T10:00:00Z");

    @Mock
    FixtureLineupRepository lineupRepository;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    TeamRepository teamRepository;

    @Mock
    PlayerRepository playerRepository;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private LineupSyncWriter writer;
    private Fixture fixture;
    private Team home;

    @BeforeEach
    void setUp() {
        writer = new LineupSyncWriter(lineupRepository, fixtureRepository, teamRepository, playerRepository,
                eventPublisher,
                Clock.fixed(NOW, ZoneOffset.UTC));
        League league = League.fromApi(1001L, "Mock League", "League", null, "Mockland", "MK", null);
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        home = Team.fromApi(2001L, "Mock United", "MUN", null, null);
        Team away = Team.fromApi(2002L, "Mock City", "MCI", null, null);
        fixture = Fixture.fromApi(FIXTURE_API_ID, season, home, away,
                OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), "Regular Season - 5");
    }

    private static final LineupDto.Colors COLORS = new LineupDto.Colors(
            new LineupDto.Kit("da291c", "ffffff", "DA291C"),
            new LineupDto.Kit("1a1a1a", "ffffff", "1a1a1a"));

    private static LineupDto lineupDto() {
        return lineupDto(COLORS);
    }

    private static LineupDto lineupDto(LineupDto.Colors colors) {
        return new LineupDto(
                new LineupDto.Team(2001L, "Mock United", null, colors),
                "4-3-3",
                List.of(slot(7001L, "Garcia", 1, "G", "1:1"), slot(7002L, "Lewandowski", 9, "F", "4:2")),
                List.of(slot(7003L, "Torres", 11, "F", null)),
                new LineupDto.Coach(5001L, "Hansi Flick", "coach.png"));
    }

    private static LineupDto.PlayerSlot slot(Long id, String name, Integer number, String pos, String grid) {
        return new LineupDto.PlayerSlot(new LineupDto.PlayerSlot.Player(id, name, number, pos, grid));
    }

    @Test
    void upsertLineups_storesStartersSubstitutesAndCoach() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup created = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(created);

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        assertThat(created.getFormation()).isEqualTo("4-3-3");
        assertThat(created.getCoachName()).isEqualTo("Hansi Flick");
        assertThat(created.getPlayers()).hasSize(3);
        assertThat(created.getPlayers()).filteredOn(FixtureLineupPlayer::isStarter).hasSize(2);
        assertThat(created.getPlayers()).filteredOn(player -> !player.isStarter())
                .singleElement()
                .extracting(FixtureLineupPlayer::getPlayerName).isEqualTo("Torres");
    }

    @Test
    void upsertLineups_storesBothKitsAsHashPrefixedUpperCaseHex() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup created = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(created);

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        assertThat(created.outfieldKit()).isEqualTo(new KitColors("#DA291C", "#FFFFFF", "#DA291C"));
        assertThat(created.goalkeeperKit()).isEqualTo(new KitColors("#1A1A1A", "#FFFFFF", "#1A1A1A"));
        assertThat(created.getKitCheckedAt()).isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
    }

    @Test
    void upsertLineups_withoutColoursStillMarksTheKitAsChecked() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup created = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(created);

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto(null)));

        assertThat(created.outfieldKit()).isNull();
        assertThat(created.goalkeeperKit()).isNull();
        assertThat(created.getKitCheckedAt())
                .as("a line-up the provider sent without colours must not be asked for again by the backfill")
                .isNotNull();
    }

    @Test
    void recordKits_fillsTheColoursOfAStoredLineUpWithoutTouchingItsPlayers() {
        FixtureLineup stored = FixtureLineup.fromApi(fixture, home);
        stored.addPlayers(List.of(FixtureLineupPlayer.fromApi(stored, 7001L, "Garcia", 1, "G", "1:1", true)));
        when(lineupRepository.findByFixtureApiId(FIXTURE_API_ID)).thenReturn(List.of(stored));

        writer.recordKits(FIXTURE_API_ID, List.of(lineupDto()));

        assertThat(stored.outfieldKit()).isEqualTo(new KitColors("#DA291C", "#FFFFFF", "#DA291C"));
        assertThat(stored.getPlayers()).singleElement()
                .extracting(FixtureLineupPlayer::getPlayerName).isEqualTo("Garcia");
    }

    @Test
    void recordKits_anAnswerWithoutColoursKeepsTheColoursAlreadyKnown() {
        FixtureLineup stored = FixtureLineup.fromApi(fixture, home);
        stored.recordKit(new KitColors("#DA291C", "#FFFFFF", "#DA291C"), null, OffsetDateTime.now());
        when(lineupRepository.findByFixtureApiId(FIXTURE_API_ID)).thenReturn(List.of(stored));

        writer.recordKits(FIXTURE_API_ID, List.of(lineupDto(null)));

        assertThat(stored.outfieldKit()).isEqualTo(new KitColors("#DA291C", "#FFFFFF", "#DA291C"));
    }

    @Test
    void recordKits_marksALineUpTheAnswerLeftOutSoItIsNotAskedForForever() {
        FixtureLineup stored = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureApiId(FIXTURE_API_ID)).thenReturn(List.of(stored));

        writer.recordKits(FIXTURE_API_ID, List.of());

        assertThat(stored.outfieldKit()).isNull();
        assertThat(stored.getKitCheckedAt()).isNotNull();
    }

    @Test
    void upsertLineups_replacesPreviousSquadOnRerun() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup existing = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.of(existing));

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));
        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository, never()).save(any());
        assertThat(existing.getPlayers()).hasSize(3);
    }

    @Test
    void upsertLineups_keepsAPlayerTheProviderHasNoIdForYet() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup created = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(created);
        LineupDto dto = new LineupDto(new LineupDto.Team(2001L, "Mock United", null, COLORS), "3-4-2-1",
                List.of(slot(7001L, "Garcia", 1, "G", "1:1"), slot(null, "Lamine N'Diaye", 6, "M", "3:1")),
                List.of(slot(null, "Hakim Dongopandji", 30, "D", null), slot(null, "Jan Peries", 31, "M", null)),
                null);

        writer.upsertLineups(FIXTURE_API_ID, List.of(dto));

        assertThat(created.getPlayers()).extracting(FixtureLineupPlayer::getPlayerName)
                .containsExactlyInAnyOrder("Garcia", "Lamine N'Diaye", "Hakim Dongopandji", "Jan Peries");
        assertThat(created.getPlayers()).filteredOn(player -> player.getPlayerApiId() == null).hasSize(3);
    }

    @Test
    void upsertLineups_replacesAStoredSquadTheProviderHasSinceCorrected() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup existing = FixtureLineup.fromApi(fixture, home);
        existing.addPlayers(List.of(FixtureLineupPlayer.fromApi(existing, 7001L, "Garcia", 1, "G", "1:1", true)));
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.of(existing));

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository).flush();
        assertThat(existing.getPlayers()).hasSize(3);
    }

    @Test
    void upsertLineups_leavesAnUnchangedSquadAlone() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup existing = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.of(existing));
        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));
        List<FixtureLineupPlayer> stored = List.copyOf(existing.getPlayers());

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository, never()).flush();
        assertThat(existing.getPlayers()).containsExactlyElementsOf(stored);
    }

    @Test
    void upsertLineups_aTeamSentWithoutPlayersKeepsTheStoredSquad() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        FixtureLineup existing = FixtureLineup.fromApi(fixture, home);
        existing.addPlayers(List.of(FixtureLineupPlayer.fromApi(existing, 7001L, "Garcia", 1, "G", "1:1", true)));
        LineupDto empty = new LineupDto(new LineupDto.Team(2001L, "Mock United", null, COLORS), null,
                List.of(), List.of(), null);

        writer.upsertLineups(FIXTURE_API_ID, List.of(empty));

        verify(lineupRepository, never()).findByFixtureAndTeam(any(), any());
        assertThat(existing.getPlayers()).singleElement()
                .extracting(FixtureLineupPlayer::getPlayerName).isEqualTo("Garcia");
    }

    @Test
    void upsertLineups_skipsWhenFixtureIsNotSynced() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.empty());

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository, never()).save(any());
    }

    @Test
    void upsertLineups_skipsRowsForUnsyncedTeams() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.empty());

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository, never()).save(any());
    }

    @Test
    void upsertLineups_announcesTheFirstLineUpOfAMatchStillToStart() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(FixtureLineup.fromApi(fixture, home));

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(eventPublisher).publishEvent(new FixtureLineupsAnnouncedEvent(FIXTURE_API_ID, NOW));
    }

    @Test
    void upsertLineups_doesNotAnnounceALineUpAlreadyKnown() {
        FixtureLineup existing = FixtureLineup.fromApi(fixture, home);
        existing.addPlayers(List.of(FixtureLineupPlayer.fromApi(existing, 7001L, "Garcia", 1, "G", "1:1", true)));
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(lineupRepository.findByFixtureApiId(FIXTURE_API_ID)).thenReturn(List.of(existing));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.of(existing));

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void upsertLineups_doesNotAnnounceTheLineUpOfAMatchUnderWay() {
        fixture.updateFromApi(fixture.getKickoffAt(), fixture.getRound(), "1H", FixtureStatus.LIVE, null, null,
                null, null, null, null, null, null);
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(FixtureLineup.fromApi(fixture, home));

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void upsertLineups_registersPlayersWeDidNotKnowUnderTheLineUpsTeam() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(FixtureLineup.fromApi(fixture, home));
        when(playerRepository.findByApiIdIn(anyCollection())).thenReturn(List.of(
                Player.fromApi(7001L, "Garcia", "Goalkeeper", 1, null, home)));

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        ArgumentCaptor<List<Player>> saved = ArgumentCaptor.forClass(List.class);
        verify(playerRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Player::getApiId, Player::getName, Player::getPosition, Player::getTeam)
                .containsExactlyInAnyOrder(
                        tuple(7002L, "Lewandowski", "Attacker", home),
                        tuple(7003L, "Torres", "Attacker", home));
    }
}
