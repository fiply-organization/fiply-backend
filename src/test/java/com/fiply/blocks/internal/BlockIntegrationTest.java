package com.fiply.blocks.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.PersonalDataContributor;
import com.fiply.shared.PersonalDataContributor.PersonalDataSection;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Sql("/db/blocks-seed.sql")
class BlockIntegrationTest {

    private static final UUID ALA = UUID.fromString("b10c0000-0000-0000-0000-000000000001");
    private static final UUID BARTEK = UUID.fromString("b10c0000-0000-0000-0000-000000000002");
    private static final UUID CELINA = UUID.fromString("b10c0000-0000-0000-0000-000000000003");
    private static final UUID DELETED = UUID.fromString("b10c0000-0000-0000-0000-000000000004");

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    BlockService blockService;

    @Autowired
    List<PersonalDataContributor> contributors;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from player_blocks where blocker_id::text like 'b10c%' "
                + "or blocked_id::text like 'b10c%'");
        jdbcTemplate.update("delete from friendships where inviter_id::text like 'b10c%' "
                + "or invitee_id::text like 'b10c%'");
    }

    @Test
    void blockedPlayersAreListedNewestFirstAndUnblockingIsSafeToRepeat() throws Exception {
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + CELINA))).andExpect(status().isNoContent());

        mockMvc.perform(as(ALA, get("/api/me/blocks")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userId").value(CELINA.toString()))
                .andExpect(jsonPath("$[0].login").value("bl_celina"))
                .andExpect(jsonPath("$[0].blockedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].userId").value(BARTEK.toString()));
        mockMvc.perform(as(BARTEK, get("/api/me/blocks")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(as(ALA, delete("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());
        mockMvc.perform(as(ALA, delete("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());

        mockMvc.perform(as(ALA, get("/api/me/blocks")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(CELINA.toString()));
    }

    @Test
    void blockingAgainKeepsTheFirstTime() throws Exception {
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());
        OffsetDateTime first = blockedAt(ALA, BARTEK);

        mockMvc.perform(as(ALA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());

        assertThat(blockedAt(ALA, BARTEK)).isEqualTo(first);
        assertThat(jdbcTemplate.queryForObject("select count(*) from player_blocks where blocker_id = ?",
                Integer.class, ALA)).isEqualTo(1);
    }

    @Test
    void aPlayerCannotBlockThemselvesNorAnAccountThatIsGone() throws Exception {
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + ALA))).andExpect(status().isUnprocessableContent());
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + DELETED))).andExpect(status().isNotFound());
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + UUID.randomUUID()))).andExpect(status().isNotFound());
    }

    @Test
    void aPlayerBlocksAtMostFiveHundredOthersButMayRepeatABlock() throws Exception {
        jdbcTemplate.update("insert into player_blocks (id, blocker_id, blocked_id, blocked_at) "
                + "select gen_random_uuid(), ?, gen_random_uuid(), now() from generate_series(1, ?)",
                ALA, BlockService.MAX_BLOCKS - 1);
        jdbcTemplate.update("insert into player_blocks (id, blocker_id, blocked_id, blocked_at) "
                + "values (gen_random_uuid(), ?, ?, now())", ALA, BARTEK);

        mockMvc.perform(as(ALA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + CELINA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("BLOCK_LIMIT_REACHED"))
                .andExpect(jsonPath("$.limit").value(BlockService.MAX_BLOCKS));
    }

    @Test
    void blockingEndsAFriendshipBetweenThePair() throws Exception {
        jdbcTemplate.update("insert into friendships (id, inviter_id, invitee_id, created_at, accepted_at) "
                + "values (gen_random_uuid(), ?, ?, now(), now())", BARTEK, ALA);

        mockMvc.perform(as(ALA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());

        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> jdbcTemplate.queryForObject(
                "select count(*) from friendships where inviter_id = ? and invitee_id = ?",
                Integer.class, BARTEK, ALA) == 0);
    }

    @Test
    void theExportCarriesOnlyTheBlocksThePlayerSet() throws Exception {
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());
        mockMvc.perform(as(CELINA, put("/api/me/blocks/" + ALA))).andExpect(status().isNoContent());

        PersonalDataSection section = contributors.stream()
                .map(contributor -> contributor.exportFor(ALA))
                .filter(found -> found.name().equals("blocks"))
                .findFirst()
                .orElseThrow();

        assertThat((List<?>) section.data()).singleElement()
                .hasFieldOrPropertyWithValue("blockedUserId", BARTEK)
                .hasFieldOrProperty("blockedAt");
    }

    @Test
    void forgettingAPlayerRemovesBlocksByThemAndAgainstThem() throws Exception {
        mockMvc.perform(as(ALA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());
        mockMvc.perform(as(CELINA, put("/api/me/blocks/" + ALA))).andExpect(status().isNoContent());
        mockMvc.perform(as(CELINA, put("/api/me/blocks/" + BARTEK))).andExpect(status().isNoContent());

        assertThat(blockService.forget(ALA)).isEqualTo(2);
        assertThat(blockService.forget(ALA)).as("a redelivered event finds nothing left").isZero();
        assertThat(jdbcTemplate.queryForList("select blocked_id from player_blocks where blocker_id::text like "
                + "'b10c%'", UUID.class)).containsExactly(BARTEK);
    }

    private OffsetDateTime blockedAt(UUID blockerId, UUID blockedId) {
        return jdbcTemplate.queryForObject("select blocked_at from player_blocks where blocker_id = ? and blocked_id = ?",
                OffsetDateTime.class, blockerId, blockedId);
    }

    private static MockHttpServletRequestBuilder as(UUID userId, MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(token -> token.subject(userId.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
