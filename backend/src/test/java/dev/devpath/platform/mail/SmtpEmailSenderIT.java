package dev.devpath.platform.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs the real sender with the real application.yml mail settings against Mailpit and against a dead server. */
class SmtpEmailSenderIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private ApplicationContextRunner runner(String host, int port) {
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(
                        org.springframework.boot.autoconfigure.AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withUserConfiguration(SmtpEmailSender.class)
                .withPropertyValues(
                        "spring.mail.host=" + host,
                        "spring.mail.port=" + port,
                        "devpath.mail.from=noreply@devpath.test",
                        "devpath.mail.from-name=DevPath Team");
    }

    @Test
    void anUnresponsiveServerRaisesEmailDeliveryExceptionWithinTheTimeout() throws IOException {
        // Accepts the TCP connection (backlog) but never sends the SMTP greeting, so only the read timeout can end it.
        try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            EmailMessage message = new EmailMessage("a@example.com", "Hi", "t", "<p>h</p>");

            runner("127.0.0.1", silent.getLocalPort()).run(ctx -> {
                EmailSender sender = ctx.getBean(EmailSender.class);
                long start = System.nanoTime();

                assertThatThrownBy(() -> sender.send(message))
                        .isInstanceOf(EmailDeliveryException.class)
                        .hasMessage("Email could not be delivered");

                assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(15));
            });
        }
    }

    @Test
    void aRefusedConnectionRaisesEmailDeliveryException() throws IOException {
        int closedPort;
        try (ServerSocket s = new ServerSocket(0)) {
            closedPort = s.getLocalPort();
        }
        EmailMessage message = new EmailMessage("a@example.com", "Hi", "t", "<p>h</p>");

        runner("127.0.0.1", closedPort)
                .run(ctx -> assertThatThrownBy(
                                () -> ctx.getBean(EmailSender.class).send(message))
                        .isInstanceOf(EmailDeliveryException.class));
    }

    @Nested
    @Testcontainers
    class WithMailpit {

        @Container
        static final GenericContainer<?> MAILPIT = new GenericContainer<>(
                        DockerImageName.parse("axllent/mailpit:v1.34.1"))
                .withExposedPorts(1025, 8025)
                .waitingFor(Wait.forHttp("/readyz").forPort(8025));

        @Test
        void deliversAMultipartMessageWithCorrectHeaders() throws Exception {
            EmailMessage message =
                    new EmailMessage("zoe@example.com", "Verify Zoë ✓", "plain Zoë", "<p>html <b>Zoë</b></p>");

            runner(MAILPIT.getHost(), MAILPIT.getMappedPort(1025))
                    .run(ctx -> ctx.getBean(EmailSender.class).send(message));

            JsonNode summary = get("/api/v1/messages").get("messages").get(0);
            JsonNode mail = get("/api/v1/message/" + summary.get("ID").asString());
            assertThat(mail.get("Subject").asString()).isEqualTo("Verify Zoë ✓");
            assertThat(mail.get("From").get("Address").asString()).isEqualTo("noreply@devpath.test");
            assertThat(mail.get("From").get("Name").asString()).isEqualTo("DevPath Team");
            assertThat(mail.get("To").get(0).get("Address").asString()).isEqualTo("zoe@example.com");
            assertThat(mail.get("Text").asString()).contains("plain Zoë");
            assertThat(mail.get("HTML").asString()).contains("<b>Zoë</b>");
        }

        private static JsonNode get(String path) throws Exception {
            URI uri = URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
            HttpResponse<String> response =
                    HTTP.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
            return JSON.readTree(response.body());
        }
    }
}
