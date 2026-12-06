package dev.devpath.platform.outbox;

import dev.devpath.platform.ids.Uuid7;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Writes outbox events in the caller's transaction, so the change and its follow-up work commit together. */
@Component
public class OutboxWriter {

    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    OutboxWriter(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(String aggregate, UUID aggregateId, String type, Map<String, ?> payload) {
        jdbc.update(
                "insert into outbox_events (id, aggregate, aggregate_id, type, payload) values (?, ?, ?, ?, ?::jsonb)",
                Uuid7.next(),
                aggregate,
                aggregateId,
                type,
                json.writeValueAsString(payload));
    }

    /**
     * Enqueues unless the same event type was already queued for this aggregate within {@code window}. Stops anyone
     * from using a public endpoint to flood one person's inbox.
     *
     * @return whether an event was written
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enqueueUnlessRecent(
            String aggregate, UUID aggregateId, String type, Map<String, ?> payload, Duration window) {
        Integer recent = jdbc.queryForObject(
                "select count(*) from outbox_events where aggregate_id = ? and type = ?"
                        + " and created_at > now() - make_interval(secs => ?)",
                Integer.class,
                aggregateId,
                type,
                window.toSeconds());
        if (recent != null && recent > 0) {
            return false;
        }
        enqueue(aggregate, aggregateId, type, payload);
        return true;
    }
}
