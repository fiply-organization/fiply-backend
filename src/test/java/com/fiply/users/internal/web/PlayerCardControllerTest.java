package com.fiply.users.internal.web;

import com.fiply.users.internal.PlayerCard;
import com.fiply.users.internal.PlayerCardService;
import com.fiply.users.internal.PlayerNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static com.fiply.users.AvatarFixtures.BEARDED;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PlayerCardControllerTest {

    private static final UUID PEER = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock
    PlayerCardService playerCardService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PlayerCardController(playerCardService))
                .setControllerAdvice(new AuthExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void card_givesTheNicknameAndAvatar() throws Exception {
        when(playerCardService.cardOf(PEER)).thenReturn(new PlayerCard(PEER, "patryk", BEARDED));

        mockMvc.perform(get("/api/users/{userId}", PEER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("patryk"))
                .andExpect(jsonPath("$.avatar.head").value("head-2"));
    }

    @Test
    void card_ofAPlayerWhoIsGone_is404() throws Exception {
        when(playerCardService.cardOf(PEER)).thenThrow(new PlayerNotFoundException(PEER));

        mockMvc.perform(get("/api/users/{userId}", PEER))
                .andExpect(status().isNotFound());
    }
}
