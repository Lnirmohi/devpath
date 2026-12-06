package dev.devpath.identity.account;

import dev.devpath.identity.token.AuthToken;
import dev.devpath.identity.token.AuthTokenPurpose;
import dev.devpath.identity.token.AuthTokenRepository;
import dev.devpath.identity.token.TokenCodec;
import dev.devpath.platform.mail.EmailSender;
import dev.devpath.platform.mail.EmailTemplates;
import dev.devpath.platform.outbox.OutboxHandler;
import dev.devpath.platform.outbox.OutboxMessage;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Creates the verification token at send time, so the outbox never holds a live secret (ADR-0010). A retry issues a
 * new token and retires the previous one. Mail settings are looked up lazily: an unconfigured server still starts, and
 * the event is retried and eventually dead-lettered with a clear error.
 */
@Component
class VerificationEmailHandler implements OutboxHandler {

    static final Duration TOKEN_LIFETIME = Duration.ofMinutes(30);

    private final UserRepository users;
    private final AuthTokenRepository tokens;
    private final ObjectProvider<EmailSender> sender;
    private final ObjectProvider<EmailTemplates> templates;

    VerificationEmailHandler(
            UserRepository users,
            AuthTokenRepository tokens,
            ObjectProvider<EmailSender> sender,
            ObjectProvider<EmailTemplates> templates) {
        this.users = users;
        this.tokens = tokens;
        this.sender = sender;
        this.templates = templates;
    }

    @Override
    public String type() {
        return EmailTypes.VERIFY_EMAIL;
    }

    @Override
    public void handle(OutboxMessage message) {
        User user = users.findById(message.aggregateId()).orElse(null);
        if (user == null || user.isEmailVerified()) {
            return;
        }
        Instant now = Instant.now();
        tokens.invalidateOpen(user.getId(), AuthTokenPurpose.EMAIL_VERIFICATION, now);
        String token = TokenCodec.newToken();
        tokens.save(new AuthToken(
                user.getId(), AuthTokenPurpose.EMAIL_VERIFICATION, TokenCodec.hash(token), now.plus(TOKEN_LIFETIME)));
        sender.getObject().send(templates.getObject().verifyEmail(user.getEmail(), token));
    }
}
