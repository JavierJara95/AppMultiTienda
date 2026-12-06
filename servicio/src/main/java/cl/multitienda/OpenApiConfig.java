package cl.multitienda;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {
    @Bean org.springdoc.core.customizers.OpenApiCustomizer seguridadDocumentada() {
        return api -> api.getPaths().forEach((ruta, item) -> item.readOperations().forEach(op -> {
            if (ruta.equals("/api/recuperacion/confirmar")) return;
            if (ruta.equals("/api/sesion/token") && op == item.getPost())
                op.addSecurityItem(new io.swagger.v3.oas.models.security.SecurityRequirement().addList("basic"));
            else op.addSecurityItem(new io.swagger.v3.oas.models.security.SecurityRequirement().addList("bearer"));
        }));
    }
    @Bean OpenAPI documentacion() {
        return new OpenAPI().info(new Info().title("MultiTienda API").version("1.1"))
            .components(new Components()
                .addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer"))
                .addSecuritySchemes("basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
    }
}
