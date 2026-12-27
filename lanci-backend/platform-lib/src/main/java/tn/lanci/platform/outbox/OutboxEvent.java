package tn.lanci.platform.outbox;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

/**
 * Envelope of an asynchronous message (architecture v1.3, section 8): id, type, occurredAt, traceId,
 * version, data. {@code secrets} (for example a raw email token) lives only until delivery and is
 * removed from the stored row once the event is SENT.
 */
public record OutboxEvent(
    UUID id,
    String type,
    JsonNode data,
    JsonNode secrets,
    Instant occurredAt,
    String traceId,
    int attempts) {

  public static final int VERSION = 1;
}
