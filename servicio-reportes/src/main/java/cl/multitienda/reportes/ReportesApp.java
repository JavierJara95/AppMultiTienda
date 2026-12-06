package cl.multitienda.reportes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Info;

@SpringBootApplication
public class ReportesApp {
    public static void main(String[] args) { SpringApplication.run(ReportesApp.class, args); }
    @Bean RestClient inventario(@Value("${multitienda.inventario-url}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000); factory.setReadTimeout(95000);
        return RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }
    @Bean OpenAPI documentacion() {
        return new OpenAPI().info(new Info().title("MultiTienda · Reportes").version("1.0"))
            .components(new Components().addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer")));
    }
}
