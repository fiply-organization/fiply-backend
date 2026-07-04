package com.typer.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

    @Bean
    OpenAPI typerOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("Typer API")
                .version("v0.0.1-SNAPSHOT")
                .description("Football prediction game backend"));
    }
}
