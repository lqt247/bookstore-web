package vn.nlu.bookstore.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI bookstoreOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Bookstore API")
                .version("v1")
                .description("Hợp đồng API giữa backend (Spring Boot) và frontend (React)."));
    }
}
