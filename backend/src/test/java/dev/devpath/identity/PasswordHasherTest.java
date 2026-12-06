package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.devpath.platform.web.ServiceBusyException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    @Test
    void hashesWithArgon2idAndVerifies() throws Exception {
        var hasher = newHasher(2, Duration.ofSeconds(10));
        String hash = hasher.hash("correct horse battery staple");
        assertThat(hash).startsWith("$argon2id$v=19$m=19456,t=2,p=1$");
        assertThat(hasher.matches("correct horse battery staple", hash)).isTrue();
        assertThat(hasher.matches("wrong password entirely", hash)).isFalse();
        assertThat(hasher.hash("correct horse battery staple")).isNotEqualTo(hash);
    }

    @Test
    void refusesWorkWhenSaturatedInsteadOfExhaustingMemory() throws Exception {
        var hasher = newHasher(1, Duration.ofMillis(1));
        try (var pool = Executors.newFixedThreadPool(8)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                Callable<Boolean> job = () -> {
                    try {
                        hasher.hash("some long enough password");
                        return true;
                    } catch (ServiceBusyException e) {
                        return false;
                    }
                };
                results.add(pool.submit(job));
            }
            int refused = 0;
            for (Future<Boolean> result : results) {
                if (!result.get()) {
                    refused++;
                }
            }
            assertThat(refused).isPositive();
        }
    }

    @Test
    void busyErrorIsASpecificException() throws Exception {
        var hasher = newHasher(0, Duration.ofMillis(1));
        assertThatThrownBy(() -> hasher.hash("whatever password")).isInstanceOf(ServiceBusyException.class);
    }

    private static dev.devpath.identity.account.PasswordHasher newHasher(int permits, Duration wait) throws Exception {
        var constructor =
                dev.devpath.identity.account.PasswordHasher.class.getDeclaredConstructor(int.class, Duration.class);
        constructor.setAccessible(true);
        return constructor.newInstance(permits, wait);
    }
}
