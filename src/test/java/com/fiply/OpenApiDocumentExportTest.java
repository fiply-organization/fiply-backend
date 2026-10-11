package com.fiply;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OpenApiDocumentExportTest {

    private static final Path EXPORT = Path.of("build", "openapi.json");

    @Autowired
    WebApplicationContext context;

    @Test
    void theContractTheClientIsGeneratedFromIsWrittenNextToTheBuild() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        ObjectMapper mapper = new ObjectMapper();
        String pretty = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(body));

        Files.createDirectories(EXPORT.getParent());
        Files.writeString(EXPORT, pretty + System.lineSeparator(), StandardCharsets.UTF_8);

        assertThat(mapper.readTree(Files.readString(EXPORT)).get("paths").size()).isPositive();
    }
}
