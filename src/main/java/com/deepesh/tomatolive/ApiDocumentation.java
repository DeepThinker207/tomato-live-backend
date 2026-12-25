package com.deepesh.tomatolive;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApiDocumentation {
    @Bean
    OpenAPI tomatoApi() {
        var bearer = new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT");
        return new OpenAPI().info(new Info().title("Tomato Live").version("1"))
                .components(new Components().addSecuritySchemes("bearer", bearer));
    }

    @Bean
    OpenApiCustomizer privateRoutes() {
        return api -> api.getPaths().forEach((path, item) -> {
            if (path.startsWith("/api/") && !path.startsWith("/api/eval/") && !path.equals("/api/payments/webhook")) {
                item.readOperations().forEach(op -> op.addSecurityItem(new SecurityRequirement().addList("bearer")));
            }
        });
    }
}
