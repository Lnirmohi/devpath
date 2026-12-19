package dev.devpath.identity.session;

import dev.devpath.platform.ids.Uuid7;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/**
 * The SQL behind refresh and logout (ADR-0029). It uses JDBC on purpose: every read goes to the database and nothing
 * is cached in a persistence context, so a read after a lock or an update cannot return a stale row, and the bulk
 * updates cannot raise an optimistic-lock error. Each update bumps {@code version} and {@code updated_at}, which the
 * JPA entities rely on. All calls run inside the caller's transaction.
 */
@Component
class RefreshStore {

    record TokenRow(UUID id, UUID sessionId, UUID familyId, Instant expiresAt, Instant usedAt, Instant revokedAt) {}

    record SessionRow(UUID userId, Instant revokedAt) {}

    private static final String TOKEN_COLUMNS = "id, session_id, family_id, expires_at, used_at, revoked_at";

    private static final RowMapper<TokenRow> TOKEN = (rs, row) -> new TokenRow(
            rs.getObject("id", UUID.class),
            rs.getObject("session_id", UUID.class),
            rs.getObject("family_id", UUID.class),
            instant(rs, "expires_at"),
            instant(rs, "used_at"),
            instant(rs, "revoked_at"));

    private final JdbcTemplate jdbc;

    RefreshStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    Optional<TokenRow> findByHash(String tokenHash) {
        return jdbc
                .query("select " + TOKEN_COLUMNS + " from refresh_tokens where token_hash = ?", TOKEN, tokenHash)
                .stream()
                .findFirst();
    }

    Optional<TokenRow> read(UUID id) {
        return jdbc.query("select " + TOKEN_COLUMNS + " from refresh_tokens where id = ?", TOKEN, id).stream()
                .findFirst();
    }

    /** Takes the session's row lock. Refresh and logout of one session run one after the other, never interleaved. */
    Optional<SessionRow> lockSession(UUID sessionId) {
        return jdbc
                .query(
                        "select user_id, revoked_at from auth_sessions where id = ? for update",
                        (rs, row) -> new SessionRow(rs.getObject("user_id", UUID.class), instant(rs, "revoked_at")),
                        sessionId)
                .stream()
                .findFirst();
    }

    /** Marks the token used. True for exactly one of any number of concurrent callers. */
    boolean claim(UUID id, Instant now) {
        Timestamp at = Timestamp.from(now);
        return jdbc.update(
                        "update refresh_tokens set used_at = ?, version = version + 1, updated_at = ?"
                                + " where id = ? and used_at is null",
                        at,
                        at,
                        id)
                == 1;
    }

    /** The next token in the same family, with the claimed token as its parent. */
    void insertChild(TokenRow parent, String tokenHash, Instant expiresAt) {
        jdbc.update(
                "insert into refresh_tokens (id, session_id, family_id, parent_id, token_hash, expires_at)"
                        + " values (?, ?, ?, ?, ?, ?)",
                Uuid7.next(),
                parent.sessionId(),
                parent.familyId(),
                parent.id(),
                tokenHash,
                Timestamp.from(expiresAt));
    }

    void touch(UUID sessionId, Instant now) {
        Timestamp at = Timestamp.from(now);
        jdbc.update(
                "update auth_sessions set last_seen_at = ?, version = version + 1, updated_at = ? where id = ?",
                at,
                at,
                sessionId);
    }

    void revokeSession(UUID sessionId, Instant now) {
        Timestamp at = Timestamp.from(now);
        jdbc.update(
                "update auth_sessions set revoked_at = ?, version = version + 1, updated_at = ?"
                        + " where id = ? and revoked_at is null",
                at,
                at,
                sessionId);
    }

    void revokeFamily(UUID familyId, Instant now) {
        Timestamp at = Timestamp.from(now);
        jdbc.update(
                "update refresh_tokens set revoked_at = ?, version = version + 1, updated_at = ?"
                        + " where family_id = ? and revoked_at is null",
                at,
                at,
                familyId);
    }
}
