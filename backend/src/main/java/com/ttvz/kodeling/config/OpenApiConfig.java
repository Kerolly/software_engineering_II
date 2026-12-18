package com.ttvz.kodeling.config;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.info.Info;
import java.util.TreeMap;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;

@Configuration
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

    @Bean
    public OpenAPI kodelingOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Kodeling API")
                .version("v1")
                .description("REST API for the Kodeling Python learning platform"))
            .servers(List.of(new Server().url("/").description("Default server")));
    }

    @Bean
    public OpenApiCustomizer deterministicSortCustomizer() {
        return openApi -> {
            if (openApi.getPaths() != null) {
                Paths sortedPaths = new Paths();
                new TreeMap<>(openApi.getPaths()).forEach(sortedPaths::addPathItem);
                openApi.setPaths(sortedPaths);
            }
            if (openApi.getComponents() != null && openApi.getComponents().getSchemas() != null) {
                openApi.getComponents().setSchemas(new TreeMap<>(openApi.getComponents().getSchemas()));
            }
        };
    }
}
