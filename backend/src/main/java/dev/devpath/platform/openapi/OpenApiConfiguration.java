package dev.devpath.platform.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfiguration {

    @Bean
    OpenAPI devPathOpenApi() {
        Schema<?> violation = object(List.of("field", "message"));
        violation.addProperty("field", new StringSchema());
        violation.addProperty("message", new StringSchema());
        Schema<?> problem = object(List.of("title", "status", "code", "requestId"));
        problem.addProperty("type", new StringSchema().format("uri"));
        problem.addProperty("title", new StringSchema());
        problem.addProperty("status", new IntegerSchema());
        problem.addProperty("detail", new StringSchema());
        problem.addProperty("instance", new StringSchema().format("uri"));
        problem.addProperty("code", new StringSchema());
        problem.addProperty("requestId", new StringSchema());
        problem.addProperty(
                "errors", new ArraySchema().items(new Schema<>().$ref("#/components/schemas/FieldViolation")));
        return new OpenAPI()
                .info(new Info().title("DevPath API").version("v0"))
                // A fixed relative server keeps the committed contract independent of host and port.
                .servers(List.of(new Server().url("/")))
                .components(new Components()
                        .addSchemas("Problem", problem)
                        .addSchemas("FieldViolation", violation)
                        // Endpoints opt in with @SecurityRequirement(name = "bearer").
                        .addSecuritySchemes(
                                "bearer",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")));
    }

    private static Schema<?> object(List<String> required) {
        Schema<Object> schema = new Schema<>();
        schema.setType("object");
        schema.setRequired(required);
        return schema;
    }
}
