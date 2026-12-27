package tn.lanci.identity.auth.domain.access.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Who changed whose access, when. Insert-only; never contains secrets. */
public record AuthzAuditEvent(
    UUID id, UUID actorId, UUID targetUserId, AuthzAction action, Map<String, Object> detail, Instant at) {

  public static AuthzAuditEvent of(
      UUID actorId, UUID targetUserId, AuthzAction action, Map<String, Object> detail, Instant at) {
    return new AuthzAuditEvent(UUID.randomUUID(), actorId, targetUserId, action, detail, at);
  }
}
