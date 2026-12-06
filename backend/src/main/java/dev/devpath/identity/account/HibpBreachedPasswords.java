package dev.devpath.identity.account;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Have I Been Pwned range API with k-anonymity: only the first five characters of the SHA-1 leave this server. Fails
 * open (ADR-0013): if the service is slow or down, sign-up proceeds and a warning is logged. The host is fixed by
 * configuration, never taken from user input.
 */
@Component
class HibpBreachedPasswords implements BreachedPasswords {

    private static final Logger log = LoggerFactory.getLogger(HibpBreachedPasswords.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final HttpClient client =
            HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final String baseUrl;

    HibpBreachedPasswords(@Value("${devpath.hibp.base-url:https://api.pwnedpasswords.com/range/}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    @Override
    public boolean isBreached(String password) {
        String sha1 = sha1Hex(password);
        String prefix = sha1.substring(0, 5);
        String suffix = sha1.substring(5);
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + prefix))
                    .timeout(TIMEOUT)
                    .header("Add-Padding", "true")
                    .header("User-Agent", "DevPath")
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Breached-password check unavailable: HTTP {}", response.statusCode());
                return false;
            }
            return containsSuffix(response.body(), suffix);
        } catch (IOException | RuntimeException e) {
            log.warn("Breached-password check unavailable: {}", e.getClass().getSimpleName());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Padding lines have a count of 0 and must not count as a match. */
    static boolean containsSuffix(String body, String suffix) {
        for (String line : body.split("\\R")) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase(suffix)) {
                String count = line.substring(colon + 1).trim();
                return !count.isEmpty() && !count.chars().allMatch(c -> c == '0');
            }
        }
        return false;
    }

    private static String sha1Hex(String password) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(password.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().withUpperCase().formatHex(digest).toUpperCase(Locale.ROOT);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
