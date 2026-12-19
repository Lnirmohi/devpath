package dev.devpath.identity.session;

import dev.devpath.identity.account.AuthEvents;
import dev.devpath.identity.session.RefreshOutcome.GraceOnly;
import dev.devpath.identity.session.RefreshOutcome.Invalid;
import dev.devpath.identity.session.RefreshOutcome.Reused;
import dev.devpath.identity.session.RefreshOutcome.Rotated;
import dev.devpath.identity.session.RefreshStore.SessionRow;
import dev.devpath.identity.session.RefreshStore.TokenRow;
import dev.devpath.identity.token.TokenCodec;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {

    /** The refresh token lives 30 days from issue and is renewed on every use (ADR-0018). */
    public static final Duration REFRESH_LIFETIME = Duration.ofDays(30);

    /** What a successful login hands to the caller. The refresh token is raw here and never stored. */
    public record StartedSession(UUID sessionId, String accessToken, String refreshToken) {}

    private final AuthSessionRepository sessions;
    private final RefreshTokenRepository refreshTokens;
    private final RefreshStore store;
    private final AccessTokens accessTokens;
    private final AuthEvents events;
    private final Duration grace;

    SessionService(
            AuthSessionRepository sessions,
            RefreshTokenRepository refreshTokens,
            RefreshStore store,
            AccessTokens accessTokens,
            AuthEvents events,
            @Value("${devpath.auth.refresh-grace:PT10S}") Duration grace) {
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.store = store;
        this.accessTokens = accessTokens;
        this.events = events;
        this.grace = grace;
    }

    /** Joins the caller's transaction so the session and its first refresh token are saved together. */
    @Transactional(propagation = Propagation.MANDATORY)
    public StartedSession start(UUID userId, String userAgent) {
        Instant now = Instant.now();
        AuthSession session = sessions.save(
                new AuthSession(userId, DeviceLabel.from(userAgent), DeviceLabel.truncate(userAgent), now));
        String refresh = TokenCodec.newToken();
        refreshTokens.save(RefreshToken.first(session.getId(), TokenCodec.hash(refresh), now.plus(REFRESH_LIFETIME)));
        return new StartedSession(session.getId(), accessTokens.issue(userId, session.getId(), now), refresh);
    }

    /**
     * Exchanges a refresh token for a new access token, and normally a new refresh token (ADR-0029).
     *
     * <p>The session row is locked first, so a refresh and a logout of one session cannot interleave. The token is
     * then claimed with one conditional update: of several concurrent callers with the same token exactly one wins.
     * A loser inside the grace window gets an access token only. A used token shown after the window means it was
     * copied, so the session and the whole token family are revoked. Nothing here throws for those cases, so the
     * revoke commits.
     */
    @Transactional
    public RefreshOutcome refresh(String rawToken) {
        if (!TokenCodec.looksValid(rawToken)) {
            return new Invalid();
        }
        Instant now = Instant.now();
        Optional<TokenRow> found = store.findByHash(TokenCodec.hash(rawToken));
        if (found.isEmpty()) {
            return new Invalid();
        }
        UUID sessionId = found.get().sessionId();
        Optional<SessionRow> session = store.lockSession(sessionId);
        if (session.isEmpty() || session.get().revokedAt() != null) {
            return new Invalid();
        }
        // Read again after the lock: a logout may have committed between the lookup and the lock.
        Optional<TokenRow> token = store.read(found.get().id());
        if (token.isEmpty()
                || token.get().revokedAt() != null
                || !token.get().expiresAt().isAfter(now)) {
            return new Invalid();
        }
        UUID userId = session.get().userId();
        if (store.claim(token.get().id(), now)) {
            String next = TokenCodec.newToken();
            store.insertChild(token.get(), TokenCodec.hash(next), now.plus(REFRESH_LIFETIME));
            store.touch(sessionId, now);
            return new Rotated(accessTokens.issue(userId, sessionId, now), next);
        }
        Instant usedAt = store.read(token.get().id()).map(TokenRow::usedAt).orElse(null);
        if (usedAt == null) {
            // Cannot happen: the claim only fails when used_at is already set, and the session lock is held.
            return new Invalid();
        }
        if (Duration.between(usedAt, now).compareTo(grace) < 0) {
            return new GraceOnly(accessTokens.issue(userId, sessionId, now));
        }
        store.revokeSession(sessionId, now);
        store.revokeFamily(token.get().familyId(), now);
        events.record(userId, "REFRESH_REUSE");
        return new Reused();
    }

    /**
     * Ends the session the token belongs to. A missing, unknown or already revoked token is not an error, so logging
     * out twice, or from a second tab, is harmless. Only an actual revoke is recorded.
     */
    @Transactional
    public void logout(String rawToken) {
        if (!TokenCodec.looksValid(rawToken)) {
            return;
        }
        Optional<TokenRow> found = store.findByHash(TokenCodec.hash(rawToken));
        if (found.isEmpty()) {
            return;
        }
        Optional<SessionRow> session = store.lockSession(found.get().sessionId());
        if (session.isEmpty() || session.get().revokedAt() != null) {
            return;
        }
        Instant now = Instant.now();
        store.revokeSession(found.get().sessionId(), now);
        store.revokeFamily(found.get().familyId(), now);
        events.record(session.get().userId(), "LOGOUT");
    }
}
