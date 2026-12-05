package dev.devpath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** Fails when the committed contract is stale. Update it with {@code ./gradlew test -Dopenapi.update=true}. */
@IntegrationTest
@ActiveProfiles({"api", "worker", "dev"})
class OpenApiContractIT {

    private static final Path CONTRACT = Path.of("../docs/api/openapi.json");

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Test
    void committedContractMatchesTheApplication() throws Exception {
        String body = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String generated = json.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(json.readTree(body))
                        .replace("\r\n", "\n")
                + "\n";
        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(CONTRACT, generated);
        }
        assertThat(CONTRACT).exists();
        assertThat(json.readTree(Files.readString(CONTRACT))).isEqualTo(json.readTree(generated));
    }
}
