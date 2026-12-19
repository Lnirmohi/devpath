package dev.devpath.identity.session;

/**
 * What a refresh attempt came to (ADR-0029). Refresh returns one of these instead of throwing, so the revoke that
 * follows a replayed token commits with the request instead of being rolled back with it.
 */
public sealed interface RefreshOutcome {

    /** The token was valid and unused: a new access token and a new refresh token (raw, never stored). */
    record Rotated(String accessToken, String refreshToken) implements RefreshOutcome {}

    /** The token was used moments ago, inside the grace window: an access token only, no new refresh token. */
    record GraceOnly(String accessToken) implements RefreshOutcome {}

    /** A used token came back after the grace window. The session and its token family are revoked. */
    record Reused() implements RefreshOutcome {}

    /** Unknown, expired or revoked token, or a revoked session. The caller never learns which. */
    record Invalid() implements RefreshOutcome {}
}
