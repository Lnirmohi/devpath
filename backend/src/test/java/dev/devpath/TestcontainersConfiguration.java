package dev.devpath;

import dev.devpath.identity.account.BreachedPasswords;
import dev.devpath.platform.mail.EmailMessage;
import dev.devpath.platform.mail.EmailSender;
import dev.devpath.platform.mail.EmailTemplates;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        // Reused between test runs only where the developer opted in (see README); CI starts fresh containers.
        return new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine")).withReuse(true);
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                .withExposedPorts(6379)
                .withReuse(true);
    }

    /** Tests never call the real breach service. */
    @Bean
    @Primary
    BreachedPasswords stubBreachedPasswords() {
        return password -> password.startsWith("breached-");
    }

    /** Collects outgoing email instead of sending it. */
    public static class CapturedEmail implements EmailSender {

        private final List<EmailMessage> sent = new CopyOnWriteArrayList<>();

        @Override
        public void send(EmailMessage message) {
            sent.add(message);
        }

        public List<EmailMessage> sent() {
            return sent;
        }

        public void clear() {
            sent.clear();
        }
    }

    @Bean
    CapturedEmail capturedEmail() {
        return new CapturedEmail();
    }

    @Bean
    EmailTemplates testEmailTemplates() {
        return new EmailTemplates("http://localhost:5173");
    }
}
