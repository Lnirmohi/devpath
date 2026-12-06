package dev.devpath.identity.session;

import dev.devpath.identity.token.TokenCodec;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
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
    private final AccessTokens accessTokens;

    SessionService(AuthSessionRepository sessions, RefreshTokenRepository refreshTokens, AccessTokens accessTokens) {
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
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
}
