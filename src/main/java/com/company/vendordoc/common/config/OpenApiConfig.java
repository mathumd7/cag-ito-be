package com.company.vendordoc.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI 3 / Swagger documentation configuration.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Changi - Invoice Management API")
                        .version("1.0.0")
                        .description("Production-Grade REST API for Invoice Management & Vendor Document Reconciliation")
                        .contact(new Contact()
                                .name("Changi Platform Engineering")
                                .email("engineering@changi.com"))
                        .license(new License()
                                .name("Proprietary")
                                .url("https://changi.com/license")))
                .servers(List.of(
                        new Server().url("/").description("Current Server Context")
                ));
    }
}
