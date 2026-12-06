package dev.devpath.identity.account;

import dev.devpath.platform.web.ServiceBusyException;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Argon2id with explicit parameters (ADR-0013). Each hash holds about 19 MiB, so only a few run at once; the rest wait
 * briefly and are then refused rather than exhausting memory.
 */
@Component
public class PasswordHasher {

    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final int PARALLELISM = 1;
    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ITERATIONS = 2;

    private final Argon2PasswordEncoder encoder =
            new Argon2PasswordEncoder(SALT_BYTES, HASH_BYTES, PARALLELISM, MEMORY_KIB, ITERATIONS);
    private final Semaphore permits;
    private final Duration wait;

    PasswordHasher(
            @Value("${devpath.security.password.max-concurrent-hashes:2}") int maxConcurrent,
            @Value("${devpath.security.password.wait:PT2S}") Duration wait) {
        this.permits = new Semaphore(maxConcurrent, true);
        this.wait = wait;
    }

    public String hash(String password) {
        acquire();
        try {
            return encoder.encode(password);
        } finally {
            permits.release();
        }
    }

    public boolean matches(String password, String hash) {
        acquire();
        try {
            return encoder.matches(password, hash);
        } finally {
            permits.release();
        }
    }

    private void acquire() {
        try {
            if (!permits.tryAcquire(wait.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new ServiceBusyException("We are busy right now. Please try again in a moment.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceBusyException("We are busy right now. Please try again in a moment.");
        }
    }
}
