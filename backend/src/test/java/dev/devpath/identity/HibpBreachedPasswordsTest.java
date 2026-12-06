package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import dev.devpath.identity.account.BreachedPasswords;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HibpBreachedPasswordsTest {

    private HttpServer server;
    private final AtomicReference<String> requestedPath = new AtomicReference<>();
    private final AtomicReference<String> paddingHeader = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = "";
    private volatile long delayMillis = 0;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/range/", exchange -> {
            requestedPath.set(exchange.getRequestURI().getPath());
            paddingHeader.set(exchange.getRequestHeaders().getFirst("Add-Padding"));
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private BreachedPasswords checker() throws Exception {
        var constructor = Class.forName("dev.devpath.identity.account.HibpBreachedPasswords")
                .getDeclaredConstructor(String.class);
        constructor.setAccessible(true);
        return (BreachedPasswords) constructor.newInstance(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/range/");
    }

    private static String sha1(String value) throws Exception {
        return HexFormat.of()
                .withUpperCase()
                .formatHex(MessageDigest.getInstance("SHA-1").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void sendsOnlyThePrefixAndAsksForPadding() throws Exception {
        String hash = sha1("password-one-two");
        body = hash.substring(5) + ":42\r\n0000000000000000000000000000000000A:0\r\n";
        assertThat(checker().isBreached("password-one-two")).isTrue();
        assertThat(requestedPath.get()).isEqualTo("/range/" + hash.substring(0, 5));
        assertThat(paddingHeader.get()).isEqualTo("true");
    }

    @Test
    void notListedMeansNotBreached() throws Exception {
        body = "0000000000000000000000000000000000A:12\r\n";
        assertThat(checker().isBreached("a-rare-passphrase-here")).isFalse();
    }

    @Test
    void paddingEntriesWithCountZeroAreNotMatches() throws Exception {
        String hash = sha1("padded-password-1");
        body = hash.substring(5) + ":0\r\n";
        assertThat(checker().isBreached("padded-password-1")).isFalse();
    }

    @Test
    void failsOpenOnServerErrors() throws Exception {
        status = 503;
        body = "unavailable";
        assertThat(checker().isBreached("any-password-at-all")).isFalse();
    }

    @Test
    void failsOpenWhenSlow() throws Exception {
        delayMillis = 4_000;
        long started = System.nanoTime();
        assertThat(checker().isBreached("any-password-at-all")).isFalse();
        assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(3_500);
    }

    @Test
    void failsOpenWhenUnreachable() throws Exception {
        var checker = checker();
        server.stop(0);
        assertThat(checker.isBreached("any-password-at-all")).isFalse();
    }
}
