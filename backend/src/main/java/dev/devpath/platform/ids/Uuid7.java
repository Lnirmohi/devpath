package dev.devpath.platform.ids;

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.UUID;

/** Time-ordered identifiers (UUIDv7, ADR-0006). Postgres 16 has no generator of its own. */
public final class Uuid7 {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Uuid7() {}

    public static UUID next() {
        return next(System.currentTimeMillis());
    }

    static UUID next(long epochMillis) {
        byte[] random = new byte[10];
        RANDOM.nextBytes(random);
        long randA = ((random[0] & 0x0F) << 8) | (random[1] & 0xFF);
        long randB = ByteBuffer.wrap(random, 2, 8).getLong() & 0x3FFFFFFFFFFFFFFFL;
        long msb = (epochMillis << 16) | 0x7000L | randA;
        long lsb = 0x8000000000000000L | randB;
        return new UUID(msb, lsb);
    }
}
