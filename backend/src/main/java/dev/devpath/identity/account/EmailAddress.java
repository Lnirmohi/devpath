package dev.devpath.identity.account;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Email normalisation: trimmed and lower-case, so one person cannot hold two accounts by changing case. */
public final class EmailAddress {

    private static final int MAX_LENGTH = 254;
    // Deliberately plain: one @, a dotted domain, no whitespace or control characters. The verification email is the
    // real check.
    private static final Pattern SHAPE =
            Pattern.compile("[^\\s@\\p{Cntrl}]{1,64}@[^\\s@\\p{Cntrl}]+\\.[^\\s@\\p{Cntrl}]{2,}");

    private EmailAddress() {}

    public static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String email = raw.strip().toLowerCase(Locale.ROOT);
        if (email.length() < 3
                || email.length() > MAX_LENGTH
                || !SHAPE.matcher(email).matches()) {
            return Optional.empty();
        }
        return Optional.of(email);
    }
}
