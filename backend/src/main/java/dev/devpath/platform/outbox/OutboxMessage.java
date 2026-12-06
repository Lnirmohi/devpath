package dev.devpath.platform.outbox;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** One unit of background work. It carries ids and a type, never a live secret (ADR-0010). */
public record OutboxMessage(UUID id, String type, UUID aggregateId, JsonNode payload, int attempts) {}
