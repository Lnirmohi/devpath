package dev.devpath.platform.outbox;

/**
 * Does the work for one outbox event type. Runs inside the transaction that claims the event, so database changes it
 * makes commit or roll back together with the event's own bookkeeping. Delivery is at-least-once: a handler must
 * tolerate running twice for the same event.
 */
public interface OutboxHandler {

    String type();

    void handle(OutboxMessage message);
}
