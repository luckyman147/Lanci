package tn.lanci.identity.admin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.identity.audit.AuditLog;
import tn.lanci.platform.events.DomainEvent;

/**
 * Other services (marketplace: moderation) tell identity what staff did, so every admin action lands in the one
 * activity log. A malformed event is dropped: it can never succeed, retrying it would only fill the failed queue.
 */
@Component
@ConditionalOnProperty(name = "lanci.mail.transport", havingValue = "rabbit")
class AuditEventListener {

  private static final Logger LOG = LoggerFactory.getLogger(AuditEventListener.class);

  private final AuditLog audit;

  AuditEventListener(AuditLog audit) {
    this.audit = audit;
  }

  @RabbitListener(queues = DomainEvent.AUDIT_QUEUE)
  void onEvent(DomainEvent event) {
    Map<String, Object> d = event.data() == null ? Map.of() : event.data();
    String action = text(d, "action");
    String targetType = text(d, "targetType");
    if (action.isEmpty() || targetType.isEmpty()) {
      LOG.warn("audit.recorded without an action or a target type, ignored");
      return;
    }
    UUID actor = null;
    try {
      String raw = text(d, "actorId");
      actor = raw.isEmpty() ? null : UUID.fromString(raw);
    } catch (IllegalArgumentException e) {
      LOG.warn("audit.recorded with a bad actor id, recorded without actor");
    }
    Object detail = d.get("detail");
    Map<String, Object> copy = new HashMap<>();
    if (detail instanceof Map<?, ?> m) {
      m.forEach((k, v) -> copy.put(String.valueOf(k), v));
    }
    String reason = text(d, "reason");
    audit.record(actor, action, targetType, text(d, "targetId").isEmpty() ? null : text(d, "targetId"),
        reason.isEmpty() ? null : reason, copy);
  }

  private static String text(Map<String, Object> data, String key) {
    Object v = data.get(key);
    return v == null ? "" : v.toString();
  }
}
