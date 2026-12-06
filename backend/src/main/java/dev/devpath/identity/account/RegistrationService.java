package dev.devpath.identity.account;

import dev.devpath.platform.ids.Uuid7;
import dev.devpath.platform.outbox.OutboxWriter;
import dev.devpath.platform.web.FieldViolation;
import dev.devpath.platform.web.RequestValidationException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sign-up. The caller always gets the same answer whether or not the address is already registered, and the password
 * is hashed in every case so response time does not give the address away (ADR-0014).
 */
@Service
public class RegistrationService {

    public static final int MIN_PASSWORD_LENGTH = 12;
    public static final int MAX_PASSWORD_LENGTH = 128;
    // At most one email of a kind per account in this window, so sign-up cannot be used to flood an inbox.
    static final Duration EMAIL_WINDOW = Duration.ofMinutes(5);

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final BreachedPasswords breached;
    private final OutboxWriter outbox;
    private final AuthEvents events;
    private final TransactionTemplate transaction;

    RegistrationService(
            UserRepository users,
            PasswordHasher hasher,
            BreachedPasswords breached,
            OutboxWriter outbox,
            AuthEvents events,
            TransactionTemplate transaction) {
        this.users = users;
        this.hasher = hasher;
        this.breached = breached;
        this.outbox = outbox;
        this.events = events;
        this.transaction = transaction;
    }

    public void register(String rawEmail, String password) {
        Optional<String> email = EmailAddress.normalize(rawEmail);
        validate(email.isPresent(), password);
        // Slow work (hashing, the breach lookup) happens before any database transaction is open.
        String hash = hasher.hash(password);
        transaction.executeWithoutResult(status -> persist(email.orElseThrow(), hash));
    }

    private void validate(boolean emailOk, String password) {
        List<FieldViolation> problems = new ArrayList<>();
        if (!emailOk) {
            problems.add(new FieldViolation("email", "Enter a valid email address."));
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            problems.add(new FieldViolation(
                    "password", "Use between " + MIN_PASSWORD_LENGTH + " and " + MAX_PASSWORD_LENGTH + " characters."));
        } else if (breached.isBreached(password)) {
            problems.add(new FieldViolation(
                    "password", "This password has appeared in a data breach. Choose a different one."));
        }
        if (!problems.isEmpty()) {
            throw new RequestValidationException(problems);
        }
    }

    private void persist(String email, String hash) {
        int inserted = users.insertIfAbsent(Uuid7.next(), email, hash);
        User user = users.findByEmail(email).orElseThrow();
        if (inserted == 1) {
            events.record(user.getId(), "SIGN_UP");
            enqueue(user.getId(), EmailTypes.VERIFY_EMAIL);
        } else if (user.isEmailVerified()) {
            events.record(user.getId(), "SIGN_UP_REPEAT_VERIFIED");
            enqueue(user.getId(), EmailTypes.ALREADY_REGISTERED);
        } else {
            // Not verified yet: the newest sign-up attempt gets a fresh verification link.
            events.record(user.getId(), "SIGN_UP_REPEAT_UNVERIFIED");
            enqueue(user.getId(), EmailTypes.VERIFY_EMAIL);
        }
    }

    private void enqueue(UUID userId, String type) {
        outbox.enqueueUnlessRecent(EmailTypes.AGGREGATE, userId, type, Map.of(), EMAIL_WINDOW);
    }
}
