package dev.devpath.identity.session;

import dev.devpath.identity.account.AuthEvents;
import dev.devpath.identity.account.EmailAddress;
import dev.devpath.identity.account.PasswordHasher;
import dev.devpath.identity.account.RegistrationService;
import dev.devpath.identity.account.User;
import dev.devpath.identity.account.UserRepository;
import dev.devpath.identity.session.SessionService.StartedSession;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Email and password login. Every failure (unknown address, wrong password, unverified or locked account) gives the
 * same error, and a password check runs in every case so response time does not reveal which addresses exist
 * (QuietLogin, ADR-0018).
 */
@Service
public class LoginService {

    public static class InvalidCredentialsException extends RuntimeException {
        InvalidCredentialsException() {
            super("Invalid email or password.");
        }
    }

    public record LoggedIn(UUID userId, String email, StartedSession session) {}

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final SessionService sessions;
    private final AuthEvents events;
    private final TransactionTemplate transaction;
    // Checked against when the address is unknown, so that path costs the same as a real one.
    private final String decoyHash;

    LoginService(
            UserRepository users,
            PasswordHasher hasher,
            SessionService sessions,
            AuthEvents events,
            TransactionTemplate transaction) {
        this.users = users;
        this.hasher = hasher;
        this.sessions = sessions;
        this.events = events;
        this.transaction = transaction;
        this.decoyHash = hasher.hash(UUID.randomUUID().toString());
    }

    public LoggedIn login(String rawEmail, String password, String userAgent) {
        Optional<User> found = EmailAddress.normalize(rawEmail).flatMap(users::findByEmail);
        // Hashing happens before any transaction is open (see RegistrationService).
        boolean passwordOk = password.length() <= RegistrationService.MAX_PASSWORD_LENGTH
                && hasher.matches(password, found.map(User::getPasswordHash).orElse(decoyHash));
        if (found.isEmpty() || !passwordOk || !canSignIn(found.get())) {
            found.ifPresent(
                    user -> transaction.executeWithoutResult(status -> events.record(user.getId(), "LOGIN_FAILED")));
            throw new InvalidCredentialsException();
        }
        User user = found.get();
        return transaction.execute(status -> {
            StartedSession started = sessions.start(user.getId(), userAgent);
            events.record(user.getId(), "LOGIN");
            return new LoggedIn(user.getId(), user.getEmail(), started);
        });
    }

    private static boolean canSignIn(User user) {
        boolean locked = user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now());
        return user.isEmailVerified() && !locked;
    }
}
