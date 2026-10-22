package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.UsersApi;
import com.fiply.users.internal.domain.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static com.fiply.users.AvatarFixtures.BEARDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@IntegrationTest
class AvatarIntegrationTest {

    private static final UUID DRAWN = UUID.fromString("a7a70000-0000-0000-0000-000000000001");
    private static final UUID PLAIN = UUID.fromString("a7a70000-0000-0000-0000-000000000002");
    private static final UUID GONE = UUID.fromString("a7a70000-0000-0000-0000-000000000003");

    @Autowired
    UserRepository userRepository;

    @Autowired
    UsersApi usersApi;

    @Autowired
    PlayerCardService playerCardService;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void givenThreePlayers() {
        cleanUp();
        insert(DRAWN, "drawn", "ACTIVE");
        insert(PLAIN, "plain", "ACTIVE");
        insert(GONE, "gone", "DELETED");
        transactionTemplate.executeWithoutResult(status ->
                userRepository.findById(DRAWN).orElseThrow().changeAvatar(BEARDED));
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from users where id in (?, ?, ?)", DRAWN, PLAIN, GONE);
    }

    @Test
    void theChosenPartsComeBackAsSaved() {
        assertThat(userRepository.findById(DRAWN).orElseThrow().getAvatar()).isEqualTo(BEARDED);
        assertThat(jdbcTemplate.queryForObject("select avatar_hair_color from users where id = ?", String.class, DRAWN))
                .isEqualTo("hair-color-2");
    }

    @Test
    void aPlayerWhoNeverChoseOneHasNoAvatarRatherThanAnEmptyOne() {
        assertThat(userRepository.findById(PLAIN).orElseThrow().getAvatar()).isNull();
    }

    @Test
    void otherModulesReadTheAvatarFromTheUserReference() {
        assertThat(usersApi.findByIds(List.of(DRAWN, PLAIN)))
                .extracting(ref -> ref.login(), ref -> ref.avatar())
                .containsExactlyInAnyOrder(
                        tuple("drawn", BEARDED),
                        tuple("plain", null));
    }

    @Test
    void aProfileOpenedFromALinkGetsTheNicknameAndAvatar() {
        PlayerCard card = playerCardService.cardOf(DRAWN);

        assertThat(card.login()).isEqualTo("drawn");
        assertThat(card.avatar()).isEqualTo(BEARDED);
    }

    @Test
    void aDeletedOrUnknownPlayerHasNoCard() {
        assertThatThrownBy(() -> playerCardService.cardOf(GONE)).isInstanceOf(PlayerNotFoundException.class);
        assertThatThrownBy(() -> playerCardService.cardOf(UUID.randomUUID()))
                .isInstanceOf(PlayerNotFoundException.class);
    }

    private void insert(UUID id, String login, String status) {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, ?, ?, 'USER', ?, 0, now(), now())
                """, id, login, login + "-avatar@example.com", status);
    }
}
