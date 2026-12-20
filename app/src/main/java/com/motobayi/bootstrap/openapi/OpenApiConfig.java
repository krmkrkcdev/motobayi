package com.motobayi.bootstrap.openapi;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/** Swagger UI'da "Authorize" butonu: Keycloak'tan alınan token ile API denenebilir. */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "PikeRO API", version = "v1",
                description = "Çok markalı servis, bayi ve distribütör yönetim platformu"),
        security = @SecurityRequirement(name = "bearer"))
@SecurityScheme(name = "bearer", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
class OpenApiConfig {
}
