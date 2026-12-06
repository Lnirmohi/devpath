package dev.devpath;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** Full application against real Postgres and Redis containers. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
// The URL is parsed even though the container's connection details replace its host and port.
@SpringBootTest(
        properties = {
            "spring.data.redis.url=redis://replaced-by-testcontainers:1",
            "devpath.outbox.poller-enabled=false",
            "devpath.tokens.allow-ephemeral-key=true",
            "devpath.security.allowed-origins=http://localhost:5173"
        })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public @interface IntegrationTest {}
