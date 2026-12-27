package tn.lanci.identity.audit;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The one activity log of the back office: who did what to whom, and why. Insert-only. Every service that acts
 * in the name of staff writes here (marketplace sends its moderation actions as events that identity records).
 */
public interface AuditLog {

  /** What a row looks like to a reader; {@code actorName} is filled from the profile when the actor is a user. */
  record Entry(UUID id, UUID actorId, String actorName, String action, String targetType, String targetId,
      String reason, Map<String, Object> detail, Instant at) {}

  record Query(String action, UUID actorId, String targetId, Instant from, Instant to, int page, int size) {}

  record Page(List<Entry> items, long total, int page, int size) {}

  void record(UUID actorId, String action, String targetType, String targetId, String reason,
      Map<String, Object> detail);

  Page search(Query query);
}
