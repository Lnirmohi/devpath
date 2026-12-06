package dev.devpath.platform.ids;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class Uuid7Test {

    @Test
    void hasVersion7AndRfcVariant() {
        UUID id = Uuid7.next();
        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
    }

    @Test
    void sortsByTime() {
        UUID earlier = Uuid7.next(1_000_000_000_000L);
        UUID later = Uuid7.next(1_000_000_000_001L);
        assertThat(earlier.toString()).isLessThan(later.toString());
    }

    @Test
    void isUniqueUnderLoad() {
        var seen = new HashSet<UUID>();
        for (int i = 0; i < 50_000; i++) {
            assertThat(seen.add(Uuid7.next())).isTrue();
        }
    }
}
