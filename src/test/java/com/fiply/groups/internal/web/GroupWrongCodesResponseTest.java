package com.fiply.groups.internal.web;

import com.fiply.groups.internal.GroupCommandService;
import com.fiply.groups.internal.GroupQueryService;
import com.fiply.groups.internal.TooManyWrongCodesException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Duration;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class GroupWrongCodesResponseTest {

    @Mock
    GroupCommandService commandService;

    @Mock
    GroupQueryService queryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new GroupController(commandService, queryService))
                .setControllerAdvice(new GroupExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void aLockedCodeEntryAnswers429WithWhenToTryAgain() throws Exception {
        when(queryService.invitation("7X3K9QMF", null))
                .thenThrow(new TooManyWrongCodesException(Duration.ofSeconds(754)));

        mockMvc.perform(get("/api/groups/by-code/7X3K9QMF"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "754"))
                .andExpect(jsonPath("$.reason").value("TOO_MANY_WRONG_CODES"))
                .andExpect(jsonPath("$.limit").value(10))
                .andExpect(jsonPath("$.retryAfterSeconds").value(754));
    }
}
