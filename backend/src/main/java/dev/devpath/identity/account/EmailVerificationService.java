package dev.devpath.identity.account;

import dev.devpath.identity.token.AuthTokenPurpose;
import dev.devpath.identity.token.AuthTokenRepository;
import dev.devpath.identity.token.TokenCodec;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmailVerificationService {

    private final AuthTokenRepository tokens;
    private final UserRepository users;
    private final AuthEvents events;

    EmailVerificationService(AuthTokenRepository tokens, UserRepository users, AuthEvents events) {
        this.tokens = tokens;
        this.users = users;
        this.events = events;
    }

    /** Every failure looks the same to the caller: wrong, expired, reused and malformed tokens are not told apart. */
    @Transactional
    public boolean verify(String token) {
        if (!TokenCodec.looksValid(token)) {
            return false;
        }
        String hash = TokenCodec.hash(token);
        Instant now = Instant.now();
        if (tokens.consume(hash, AuthTokenPurpose.EMAIL_VERIFICATION, now) != 1) {
            events.record(null, "EMAIL_VERIFICATION_REJECTED");
            return false;
        }
        var consumed = tokens.findByTokenHash(hash).orElseThrow();
        users.markEmailVerified(consumed.getUserId(), now);
        events.record(consumed.getUserId(), "EMAIL_VERIFIED");
        return true;
    }
}
