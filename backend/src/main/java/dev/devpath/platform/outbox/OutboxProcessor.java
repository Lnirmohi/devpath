package dev.devpath.platform.outbox;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Claims due events one at a time with {@code FOR UPDATE SKIP LOCKED}, so several workers never take the same event.
 * A failing handler is rolled back and the event is retried later with exponential backoff, then dead-lettered.
 */
@Component
public class OutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);
    private static final int MAX_ERROR_LENGTH = 500;

    private record Row(UUID id, String type, UUID aggregateId, String payload, int attempts) {}

    private sealed interface Outcome {
        record Empty() implements Outcome {}

        record Done() implements Outcome {}

        record Failed(UUID id, String error) implements Outcome {}
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final JsonMapper json;
    private final OutboxProperties properties;
    private final Map<String, OutboxHandler> handlers;

    OutboxProcessor(
            JdbcTemplate jdbc,
            PlatformTransactionManager transactionManager,
            JsonMapper json,
            OutboxProperties properties,
            List<OutboxHandler> handlers) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
        this.json = json;
        this.properties = properties;
        this.handlers = handlers.stream().collect(Collectors.toMap(OutboxHandler::type, Function.identity()));
    }

    /** Processes up to {@code max} due events and returns how many were handled successfully. */
    public int drain(int max) {
        int done = 0;
        for (int i = 0; i < max; i++) {
            Outcome outcome = claimAndRun();
            if (outcome instanceof Outcome.Empty) {
                break;
            }
            if (outcome instanceof Outcome.Failed failed) {
                recordFailure(failed);
            } else {
                done++;
            }
        }
        return done;
    }

    private Outcome claimAndRun() {
        return transaction.execute(status -> {
            List<Row> rows = jdbc.query(
                    "select id, type, aggregate_id, payload::text, attempts from outbox_events"
                            + " where published_at is null and dead_at is null and next_attempt_at <= now()"
                            + " order by next_attempt_at, id limit 1 for update skip locked",
                    (rs, n) -> new Row(
                            rs.getObject("id", UUID.class),
                            rs.getString("type"),
                            rs.getObject("aggregate_id", UUID.class),
                            rs.getString("payload"),
                            rs.getInt("attempts")));
            if (rows.isEmpty()) {
                return new Outcome.Empty();
            }
            Row row = rows.getFirst();
            try {
                OutboxHandler handler = handlers.get(row.type());
                if (handler == null) {
                    throw new IllegalStateException("No handler for event type " + row.type());
                }
                handler.handle(new OutboxMessage(
                        row.id(), row.type(), row.aggregateId(), json.readTree(row.payload()), row.attempts()));
                jdbc.update("update outbox_events set published_at = now(), last_error = null where id = ?", row.id());
                return new Outcome.Done();
            } catch (RuntimeException e) {
                status.setRollbackOnly();
                log.warn("Outbox event {} ({}) failed", row.id(), row.type(), e);
                return new Outcome.Failed(row.id(), describe(e));
            }
        });
    }

    private void recordFailure(Outcome.Failed failed) {
        // Backoff 10 s, 20 s, 40 s ... capped at one hour.
        transaction.executeWithoutResult(status -> jdbc.update(
                "update outbox_events set attempts = attempts + 1, last_error = ?,"
                        + " next_attempt_at = now() + make_interval(secs => least(10 * power(2, attempts), 3600)),"
                        + " dead_at = case when attempts + 1 >= ? then now() end where id = ?",
                failed.error(),
                properties.maxAttempts(),
                failed.id()));
    }

    private static String describe(RuntimeException e) {
        String text = e.getClass().getSimpleName() + ": " + e.getMessage();
        return text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) : text;
    }
}
