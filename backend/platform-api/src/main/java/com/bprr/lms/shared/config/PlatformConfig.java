package com.bprr.lms.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class PlatformConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    OpenAPI lmsOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Online Learning Marketplace API").version("v1")
                        .description("Versioned REST API for learners, instructors and administrators. "
                                + "Errors use RFC 9457 problem details with a stable 'code'. "
                                + "Send X-Correlation-Id to trace requests and Idempotency-Key on checkout/refund/payout calls.")
                        .license(new License().name("Proprietary")))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
