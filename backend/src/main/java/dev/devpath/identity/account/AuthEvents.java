package dev.devpath.identity.account;

import dev.devpath.platform.ids.Uuid7;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Append-only security log. It never stores emails or secrets, and IP addresses arrive in a later step (ADR-0016). */
@Component
public class AuthEvents {

    private final JdbcTemplate jdbc;

    AuthEvents(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID userId, String type) {
        jdbc.update("insert into auth_events (id, user_id, type) values (?, ?, ?)", Uuid7.next(), userId, type);
    }

    /** Retention: security events are kept for 90 days (ADR-0011). */
    @Transactional
    public int deleteOlderThanDays(int days) {
        return jdbc.update("delete from auth_events where created_at < now() - make_interval(days => ?)", days);
    }
}
